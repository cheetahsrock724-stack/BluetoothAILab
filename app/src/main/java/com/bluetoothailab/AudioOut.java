package com.bluetoothailab;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;

/**
 * Plays the test jingle through Android's media route.
 *
 * <p>Android owns audio routing, so this asks for the two routes a Bluetooth headset can offer: the
 * A2DP media output first, then call audio (SCO), which is the only route some earbuds expose to an
 * app. Each attempt reports the route it actually used, so the screen never claims a GATT-only
 * peripheral heard anything. All work happens on a background thread; the listener is called once.
 */
final class AudioOut {

    interface Listener {
        void onRoute(String route);
    }

    private final Context context;

    AudioOut(Context context) {
        this.context = context;
    }

    void play(BluetoothDevice device, final Listener listener) {
        final AudioManager manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        String address = null;
        try {
            address = device == null ? null : device.getAddress();
        } catch (SecurityException ignored) {
        }
        final String target = address;
        new Thread(new Runnable() {
            @Override
            public void run() {
                AudioDeviceInfo a2dp = output(manager, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, target);
                if (a2dp != null && playOn(a2dp, AudioAttributes.USAGE_MEDIA)) {
                    listener.onRoute(nameOf(manager, a2dp) + " · A2DP");
                    return;
                }
                AudioDeviceInfo sco = output(manager, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, target);
                if (sco != null && startSco(manager, sco)) {
                    boolean played = playOn(null, AudioAttributes.USAGE_VOICE_COMMUNICATION);
                    stopSco(manager);
                    listener.onRoute(played ? nameOf(manager, sco) + " · call audio (SCO)"
                            : "this phone's speaker · SCO route failed");
                    return;
                }
                playOn(null, AudioAttributes.USAGE_MEDIA);
                listener.onRoute(target == null ? "this phone's speaker"
                        : "this phone's speaker · no A2DP or call route to this device");
            }
        }, "test-tone").start();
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

    private String nameOf(AudioManager manager, AudioDeviceInfo device) {
        CharSequence name = device.getProductName();
        return name == null || name.length() == 0 ? "Bluetooth audio route" : name.toString();
    }

    /** Switches call audio to the headset, which is how earbuds that expose no A2DP route still sound. */
    private boolean startSco(AudioManager manager, AudioDeviceInfo sco) {
        if (manager == null) {
            return false;
        }
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                return manager.setCommunicationDevice(sco);
            }
            manager.startBluetoothSco();
            manager.setBluetoothScoOn(true);
            Thread.sleep(900);
            return manager.isBluetoothScoOn();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void stopSco(AudioManager manager) {
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                manager.clearCommunicationDevice();
            } else {
                manager.stopBluetoothSco();
                manager.setBluetoothScoOn(false);
            }
        } catch (RuntimeException ignored) {
        }
    }

    private boolean playOn(AudioDeviceInfo preferred, int usage) {
        short[] samples = TonePlayer.render();
        AudioTrack track = null;
        try {
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(TonePlayer.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.length * 2)
                    .build();
            if (preferred != null) {
                track.setPreferredDevice(preferred);
            }
            track.write(samples, 0, samples.length);
            track.play();
            Thread.sleep(TonePlayer.durationMs() + 250);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (RuntimeException e) {
            return false;
        } finally {
            if (track != null) {
                try {
                    track.stop();
                } catch (IllegalStateException ignored) {
                }
                track.release();
            }
        }
    }
}
