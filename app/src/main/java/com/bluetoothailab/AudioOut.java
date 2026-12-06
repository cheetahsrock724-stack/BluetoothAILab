package com.bluetoothailab;

import android.annotation.TargetApi;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRouting;
import android.media.MediaRouter;
import android.media.AudioTrack;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Plays the test jingle through Android's media route.
 *
 * <p>Android owns audio routing, so this asks for the two routes a Bluetooth headset can offer: the
 * A2DP media output first, then call audio (SCO), which is the only route some earbuds expose to an
 * app. It then asks Android which output the sound was actually routed to and reports that, so the
 * screen never claims earbuds heard the tone when it came out of the phone's speaker. All work
 * happens on a background thread; the listener is called once, and the one-tone-at-a-time flag is
 * released even when routing fails.
 */
final class AudioOut {

    interface Listener {
        void onRoute(String route);
    }

    interface CheckListener {
        void onResult(AudioCheck result);
    }

    /** The testable seam over AudioTrack: production builds wrap the platform track. */
    interface Track {
        void addRoutingListener();
        boolean setPreferredDevice(AudioDeviceInfo preferred);
        int write(short[] samples, int offset, int size);
        void setVolume(float volume);
        void play();
        AudioDeviceInfo routedDevice();
        void stop();
        void release();
    }

    interface TrackFactory {
        Track create(int usage, int bufferBytes) throws Exception;
    }

    /** The route source seam lets a test make every media/SCO attempt fail without a radio. */
    interface RouteProvider {
        AudioDeviceInfo media(String address);
        AudioDeviceInfo sco(String address);
        boolean startSco(AudioDeviceInfo sco, int previousMode);
        void stopSco(int previousMode);
    }

    /** One AudioTrack attempt: whether playback started, the route, or why it failed. */
    private static final class Attempt {
        final AudioDeviceInfo device;
        final String failure;
        final boolean started;

        private Attempt(AudioDeviceInfo device, String failure, boolean started) {
            this.device = device;
            this.failure = failure;
            this.started = started;
        }

        static Attempt skipped() {
            return new Attempt(null, null, false);
        }

        static Attempt played(AudioDeviceInfo device) {
            return new Attempt(device, null, true);
        }

        static Attempt failed(String failure) {
            return new Attempt(null, failure, false);
        }
    }

    private static final AudioManager.OnAudioFocusChangeListener FOCUS =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override public void onAudioFocusChange(int focusChange) {
                }
            };

    /** Kept separate so API 23 never resolves AudioRouting, which was added in API 24. */
    @TargetApi(24)
    private static final class TrackRouting {
        static void add(AudioTrack track) {
            track.addOnRoutingChangedListener(new AudioRouting.OnRoutingChangedListener() {
                @Override public void onRoutingChanged(AudioRouting router) {
                    // Registration itself is what makes some audio HALs honour the request.
                }
            }, null);
        }
    }

    private static final TrackFactory AUDIO_TRACK_FACTORY = new TrackFactory() {
        @Override public Track create(int usage, int bufferBytes) {
            final AudioTrack track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(usage == AudioAttributes.USAGE_VOICE_COMMUNICATION
                                    ? AudioAttributes.CONTENT_TYPE_SPEECH
                                    : AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(TonePlayer.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(bufferBytes)
                    .build();
            return new Track() {
                @Override public void addRoutingListener() {
                    if (Build.VERSION.SDK_INT >= 24) {
                        TrackRouting.add(track);
                    }
                }

                @Override public boolean setPreferredDevice(AudioDeviceInfo preferred) {
                    return track.setPreferredDevice(preferred);
                }

                @Override public int write(short[] samples, int offset, int size) {
                    return track.write(samples, offset, size);
                }

                @Override public void setVolume(float volume) {
                    track.setVolume(volume);
                }

                @Override public void play() {
                    track.play();
                }

                @Override public AudioDeviceInfo routedDevice() {
                    return Build.VERSION.SDK_INT >= 24 ? track.getRoutedDevice() : null;
                }

                @Override public void stop() {
                    track.stop();
                }

                @Override public void release() {
                    track.release();
                }
            };
        }
    };

    private final Context context;
    private final ToneRun toneRun = new ToneRun();
    private final TrackFactory trackFactory;
    private final RouteProvider routeProvider;
    private volatile ToneTrace lastTrace = ToneTrace.empty();
    private final AtomicBoolean checking = new AtomicBoolean();

    AudioOut(Context context) {
        this(context, AUDIO_TRACK_FACTORY, null);
    }

    AudioOut(Context context, TrackFactory trackFactory, RouteProvider routeProvider) {
        this.context = context;
        this.trackFactory = trackFactory;
        this.routeProvider = routeProvider;
    }

    /** The outputs and attempts from the most recent tone, for the on-screen diagnostic. */
    ToneTrace lastTrace() {
        return lastTrace;
    }

    /** Every output Android reports, so a screen can show the routes a tone would use. */
    List<AudioRoute.Output> outputs() {
        List<AudioRoute.Output> found = new ArrayList<>();
        AudioManager manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (manager == null) {
            return found;
        }
        try {
            for (AudioDeviceInfo output : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                CharSequence name = output.getProductName();
                found.add(new AudioRoute.Output(output.getType(), name == null ? null : name.toString()));
            }
        } catch (SecurityException ignored) {
        }
        return found;
    }

    /** Checks Android's Bluetooth music connection and current media route without playing the tone. */
    void check(final CheckListener listener) {
        if (toneRun.running() || !checking.compareAndSet(false, true)) {
            listener.onResult(AudioCheck.busy());
            return;
        }
        Thread thread = new Thread(new Runnable() {
            @Override public void run() {
                AudioCheck result;
                try {
                    result = checkNow();
                } catch (RuntimeException e) {
                    result = AudioCheck.error(e.getClass().getSimpleName());
                } finally {
                    checking.set(false);
                }
                listener.onResult(result);
            }
        }, "audio-check");
        try {
            thread.start();
        } catch (RuntimeException e) {
            checking.set(false);
            listener.onResult(AudioCheck.error("Could not start the check"));
        }
    }

    private AudioCheck checkNow() {
        AudioManager manager = context == null ? null
                : (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        if (manager == null) {
            return AudioCheck.error("Audio service is unavailable");
        }
        List<AudioDeviceInfo> music = new ArrayList<>();
        try {
            for (AudioDeviceInfo output : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if (isMusicOutput(output)) {
                    music.add(output);
                }
            }
        } catch (SecurityException e) {
            return AudioCheck.error("Bluetooth permission is not granted");
        }
        StringBuilder names = new StringBuilder();
        for (AudioDeviceInfo output : music) {
            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(route(output));
        }
        AudioDeviceInfo active = probeMediaRoute();
        if (active == null) {
            return AudioCheck.of(!music.isEmpty(), names.toString(), false, 0, "");
        }
        return AudioCheck.of(!music.isEmpty(), names.toString(), true,
                active.getType(), route(active));
    }

    /** Plays silence for a fraction of a second only to ask Android where media audio is routed. */
    private AudioDeviceInfo probeMediaRoute() {
        short[] samples = TonePlayer.render();
        Track track = null;
        try {
            track = trackFactory.create(AudioAttributes.USAGE_MEDIA, samples.length * 2);
            track.addRoutingListener();
            track.setVolume(0f);
            if (track.write(samples, 0, samples.length) < samples.length) {
                return null;
            }
            track.play();
            Thread.sleep(350);
            return track.routedDevice();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        } finally {
            if (track != null) {
                try {
                    track.stop();
                } catch (RuntimeException ignored) {
                }
                try {
                    track.release();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    void play(BluetoothDevice device, final Listener listener) {
        final AudioManager manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        String address = null;
        try {
            address = device == null ? null : device.getAddress();
        } catch (SecurityException ignored) {
        }
        final String target = address;
        boolean started = toneRun.start(new ToneRun.Work() {
            @Override
            public String play() {
                return routeReport(manager, target);
            }
        }, new ToneRun.Report() {
            @Override
            public void onRoute(String route) {
                listener.onRoute(route);
            }
        });
        if (!started) {
            lastTrace = ToneTrace.empty();
            listener.onRoute("a test tone is already playing");
        }
    }

    /**
     * Tries A2DP, LE audio and hearing-aid media outputs, then call audio, and reports what
     * Android actually reached. Audio focus is held only for the jingle so another app cannot
     * leave the route ducked or silent.
     */
    String routeReport(AudioManager manager, String target) {
        ToneTrace trace = new ToneTrace();
        lastTrace = trace;
        traceOutputs(manager, trace);

        int focus = requestFocus(manager);
        int previousMode = manager == null ? AudioManager.MODE_NORMAL : manager.getMode();
        RouteProvider routes = routeProvider != null ? routeProvider : new ManagerRoutes(manager);
        MediaRouter.RouteInfo previousRoute = selectBluetoothMediaRoute(trace);
        try {
            AudioDeviceInfo media = routes.media(target);
            Attempt mediaAttempt = media == null ? Attempt.skipped()
                    : playOn(media, AudioAttributes.USAGE_MEDIA, true);
            trace.attempt("First try — Bluetooth music", attemptResult(mediaAttempt));
            AudioDeviceInfo played = mediaAttempt.device;
            boolean started = mediaAttempt.started;
            String failure = mediaAttempt.failure;
            if (isHeadset(played)) {
                return finished(trace, played, manager);
            }
            // Some phones accept setPreferredDevice and still use the speaker. In that case ask
            // Android's own media policy for the connected A2DP/LE device before trying call audio.
            if (media != null && started) {
                Attempt defaultMedia = playOn(null, AudioAttributes.USAGE_MEDIA, true);
                trace.attempt("Second try — Android's normal music route", attemptResult(defaultMedia));
                if (defaultMedia.failure != null) {
                    failure = defaultMedia.failure;
                }
                if (isHeadset(defaultMedia.device)) {
                    return finished(trace, defaultMedia.device, manager);
                }
                if (played == null) {
                    played = defaultMedia.device;
                }
            }
            AudioDeviceInfo sco = routes.sco(target);
            if (sco == null) {
                trace.attempt("Third try — Bluetooth call mode", "Android did not report a call-mode device");
            } else if (!routes.startSco(sco, previousMode)) {
                trace.attempt("Third try — Bluetooth call mode", "Android could not start it");
            } else {
                Attempt scoAttempt = playOn(sco, AudioAttributes.USAGE_VOICE_COMMUNICATION, true);
                routes.stopSco(previousMode);
                trace.attempt("Third try — Bluetooth call mode", attemptResult(scoAttempt));
                started |= scoAttempt.started;
                if (scoAttempt.failure != null) {
                    failure = scoAttempt.failure;
                }
                if (isHeadset(scoAttempt.device)) {
                    return finished(trace, scoAttempt.device, manager);
                }
                if (played == null) {
                    played = scoAttempt.device;
                }
            }
            if (played == null && !started) {
                Attempt fallback = playOn(null, AudioAttributes.USAGE_MEDIA, false);
                trace.attempt("Last try — phone speaker", attemptResult(fallback));
                started |= fallback.started;
                if (fallback.failure != null) {
                    failure = fallback.failure;
                }
                played = fallback.device;
            } else if (!isHeadset(played)) {
                // The Bluetooth probes were silent on purpose. Play a normal tone so a missing
                // headset route is still audible, and report the speaker route honestly.
                Attempt fallback = playOn(null, AudioAttributes.USAGE_MEDIA, false);
                trace.attempt("Last try — phone speaker", attemptResult(fallback));
                started |= fallback.started;
                if (fallback.failure != null) {
                    failure = fallback.failure;
                }
                if (fallback.device != null) {
                    played = fallback.device;
                }
            }
            if (played == null) {
                if (started) {
                    return finished(trace, null, manager);
                }
                String result = ToneReport.failure(failure) + volume(manager);
                trace.finalRoute(result);
                return result;
            }
            String where = route(played);
            if (target != null) {
                where = where + " · no Bluetooth audio route to this device";
            }
            trace.finalRoute(where + volume(manager));
            return trace.finalRoute();
        } finally {
            restoreMediaRoute(previousRoute);
            abandonFocus(manager, focus);
            restoreMode(manager, previousMode);
        }
    }

    /**
     * The platform MediaRouter owns the system media route. Selecting its Bluetooth A2DP route is
     * the part that works on phones that ignore AudioTrack.setPreferredDevice().
     */
    @TargetApi(24)
    @SuppressWarnings("deprecation")
    private MediaRouter.RouteInfo selectBluetoothMediaRoute(ToneTrace trace) {
        if (context == null || Build.VERSION.SDK_INT < 24) {
            return null;
        }
        try {
            MediaRouter router = (MediaRouter) context.getSystemService(Context.MEDIA_ROUTER_SERVICE);
            if (router == null) {
                return null;
            }
            MediaRouter.RouteInfo previous =
                    router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO);
            MediaRouter.RouteInfo bluetooth = null;
            for (int i = 0; i < router.getRouteCount(); i++) {
                MediaRouter.RouteInfo route = router.getRouteAt(i);
                if (route.getDeviceType() == MediaRouter.RouteInfo.DEVICE_TYPE_BLUETOOTH) {
                    bluetooth = route;
                    break;
                }
            }
            if (bluetooth != null && bluetooth != previous) {
                router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, bluetooth);
                Thread.sleep(300);
                trace.attempt("Android system music route", "Bluetooth selected");
            }
            return previous;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private void restoreMediaRoute(MediaRouter.RouteInfo previous) {
        if (context == null || previous == null) {
            return;
        }
        try {
            MediaRouter router = (MediaRouter) context.getSystemService(Context.MEDIA_ROUTER_SERVICE);
            if (router != null) {
                router.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, previous);
            }
        } catch (RuntimeException ignored) {
        }
    }

    /** Lists each Bluetooth output and checks whether this AudioTrack accepts it as preferred. */
    private void traceOutputs(AudioManager manager, ToneTrace trace) {
        if (manager == null) {
            return;
        }
        List<AudioDeviceInfo> outputs = new ArrayList<>();
        try {
            for (AudioDeviceInfo output : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if (isHeadset(output)) {
                    outputs.add(output);
                }
            }
        } catch (SecurityException e) {
            trace.note("Audio outputs unavailable (permission denied)");
            return;
        }
        if (outputs.isEmpty()) {
            trace.note("No Bluetooth outputs reported");
            return;
        }
        Track probe = null;
        boolean canTest = true;
        try {
            probe = trackFactory.create(AudioAttributes.USAGE_MEDIA,
                    TonePlayer.render().length * 2);
            probe.addRoutingListener();
        } catch (Exception e) {
            canTest = false;
        }
        try {
            for (AudioDeviceInfo output : outputs) {
                String label = route(output) + " (#" + output.getId() + ")";
                Boolean accepted = null;
                if (canTest) {
                    try {
                        accepted = probe.setPreferredDevice(output);
                    } catch (RuntimeException ignored) {
                    }
                }
                trace.output(label, accepted);
            }
        } finally {
            if (probe != null) {
                try {
                    probe.release();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    private String attemptResult(Attempt attempt) {
        if (attempt.failure != null) {
            return "failed · " + attempt.failure;
        }
        if (!attempt.started) {
            return "not tried";
        }
        return attempt.device == null ? "Android did not say the route" : route(attempt.device);
    }

    private String finished(ToneTrace trace, AudioDeviceInfo device, AudioManager manager) {
        String result = device == null ? "audio output · route not reported"
                : route(device);
        result = result + volume(manager);
        trace.finalRoute(result);
        return result;
    }

    private int requestFocus(AudioManager manager) {
        if (manager == null) {
            return AudioManager.AUDIOFOCUS_REQUEST_FAILED;
        }
        try {
            return manager.requestAudioFocus(FOCUS, AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
        } catch (RuntimeException e) {
            return AudioManager.AUDIOFOCUS_REQUEST_FAILED;
        }
    }

    private void abandonFocus(AudioManager manager, int focus) {
        if (manager != null && focus == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            try {
                manager.abandonAudioFocus(FOCUS);
            } catch (RuntimeException ignored) {
            }
        }
    }

    private void restoreMode(AudioManager manager, int mode) {
        if (manager == null) {
            return;
        }
        try {
            manager.setMode(mode);
        } catch (RuntimeException ignored) {
        }
    }

    /** Production RouteProvider that delegates to the platform AudioManager. */
    private final class ManagerRoutes implements RouteProvider {
        private final AudioManager manager;

        ManagerRoutes(AudioManager manager) {
            this.manager = manager;
        }

        @Override public AudioDeviceInfo media(String address) {
            return mediaOutput(manager, address);
        }

        @Override public AudioDeviceInfo sco(String address) {
            return output(manager, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, address);
        }

        @Override public boolean startSco(AudioDeviceInfo sco, int previousMode) {
            return AudioOut.this.startSco(manager, sco, previousMode);
        }

        @Override public void stopSco(int previousMode) {
            AudioOut.this.stopSco(manager, previousMode);
        }
    }

    /** A2DP first, then LE audio / hearing-aid outputs that some earbuds expose instead. */
    private AudioDeviceInfo mediaOutput(AudioManager manager, String address) {
        AudioDeviceInfo media = output(manager, AudioRoute.BLUETOOTH_A2DP, address);
        if (media == null) {
            media = output(manager, AudioRoute.BLE_HEADSET, address);
        }
        if (media == null) {
            media = output(manager, AudioRoute.BLE_SPEAKER, address);
        }
        if (media == null) {
            media = output(manager, AudioRoute.HEARING_AID, address);
        }
        return media;
    }

    private String volume(AudioManager manager) {
        return manager != null && manager.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
                ? " · media volume is 0" : "";
    }

    private boolean isHeadset(AudioDeviceInfo device) {
        return device != null && AudioRoute.isHeadset(device.getType());
    }

    /** Music outputs only; a SCO output is call audio, not a media connection. */
    private boolean isMusicOutput(AudioDeviceInfo device) {
        if (device == null) {
            return false;
        }
        int type = device.getType();
        return type == AudioRoute.BLUETOOTH_A2DP
                || type == AudioRoute.BLE_HEADSET
                || type == AudioRoute.BLE_SPEAKER
                || type == AudioRoute.HEARING_AID;
    }

    private String route(AudioDeviceInfo device) {
        CharSequence name = device.getProductName();
        return AudioRoute.label(device.getType(), name == null ? null : name.toString());
    }

    private AudioDeviceInfo output(AudioManager manager, int type, String address) {
        if (manager == null) {
            return null;
        }
        AudioDeviceInfo anyOfType = null;
        try {
            for (AudioDeviceInfo output : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                if (output.getType() != type) {
                    continue;
                }
                // A BLE scan reports a different address from the Classic A2DP link to the same
                // earbuds, so an exact match wins but any connected route of this kind is next.
                if (address != null && Build.VERSION.SDK_INT >= 28 && address.equals(output.getAddress())) {
                    return output;
                }
                if (anyOfType == null) {
                    anyOfType = output;
                }
            }
        } catch (SecurityException ignored) {
        }
        return anyOfType;
    }

    /** Switches call audio to the headset, which is how earbuds that expose no A2DP route still sound. */
    private boolean startSco(AudioManager manager, AudioDeviceInfo sco, int previousMode) {
        if (manager == null) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                boolean set = manager.setCommunicationDevice(sco);
                if (set) {
                    manager.setMode(AudioManager.MODE_IN_COMMUNICATION);
                } else {
                    restoreMode(manager, previousMode);
                }
                return set;
            }
            manager.startBluetoothSco();
            manager.setBluetoothScoOn(true);
            Thread.sleep(900);
            boolean on = manager.isBluetoothScoOn();
            if (!on) {
                restoreMode(manager, previousMode);
            }
            return on;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            restoreMode(manager, previousMode);
            return false;
        } catch (RuntimeException e) {
            restoreMode(manager, previousMode);
            return false;
        }
    }

    private void stopSco(AudioManager manager, int previousMode) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                manager.clearCommunicationDevice();
            } else {
                manager.stopBluetoothSco();
                manager.setBluetoothScoOn(false);
            }
            manager.setMode(previousMode);
        } catch (RuntimeException ignored) {
        }
    }

    /**
     * Plays the jingle and returns the output Android says it went to, or null when playback could
     * not start. {@code getRoutedDevice} only exists from Android 7, so an older platform reports
     * the route it asked for instead of claiming a verified one.
     */
    private Attempt playOn(AudioDeviceInfo preferred, int usage, boolean requireHeadset) {
        short[] samples = TonePlayer.render();
        Track track = null;
        try {
            track = trackFactory.create(usage, samples.length * 2);
            track.addRoutingListener();
            // Probe silently first: a preferred route that Android ignores must not blare the tone
            // from the phone speaker before the fallback gets a chance.
            if (requireHeadset) {
                track.setVolume(0f);
            }
            if (preferred != null) {
                track.setPreferredDevice(preferred);
            }
            int written = track.write(samples, 0, samples.length);
            if (written < samples.length) {
                return Attempt.failed("AudioTrack write returned " + written + " of " + samples.length + " samples");
            }
            track.play();
            int waited = 0;
            AudioDeviceInfo routed = null;
            if (requireHeadset) {
                // getRoutedDevice is only valid while playing; give the policy a moment to settle.
                while (waited < 600) {
                    Thread.sleep(100);
                    waited += 100;
                    AudioDeviceInfo current = track.routedDevice();
                    if (current != null) {
                        routed = current;
                    }
                    if (isHeadset(routed)) {
                        break;
                    }
                }
                if (routed != null && !isHeadset(routed)) {
                    return Attempt.played(routed);
                }
                track.setVolume(1f);
            }
            Thread.sleep(Math.max(150, TonePlayer.durationMs() - waited + 250));
            routed = track.routedDevice();
            if (routed == null && Build.VERSION.SDK_INT < 24) {
                routed = preferred;
            }
            return Attempt.played(routed);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Attempt.failed("AudioTrack playback interrupted");
        } catch (Exception e) {
            String message = e.getMessage();
            return Attempt.failed("AudioTrack " + e.getClass().getSimpleName()
                    + (message == null || message.isEmpty() ? "" : " · " + message));
        } finally {
            if (track != null) {
                try {
                    track.stop();
                } catch (RuntimeException ignored) {
                }
                try {
                    track.release();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }
}
