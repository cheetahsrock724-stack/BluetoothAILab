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
 * <p>The app does not open an audio channel to a Bluetooth device - Android owns that. It renders
 * the tone, asks the media stack for its output devices, prefers the A2DP output that belongs to the
 * selected device, and reports which route the sound took so the screen never implies audio reached
 * a device that only speaks GATT.
 */
final class AudioOut {

    interface Listener {
        void onAudioLog(String message);
    }

    private final Context context;

    AudioOut(Context context) {
        this.context = context;
    }

    /** Starts playback and returns a readable route description; nothing blocks the UI thread. */
    String play(BluetoothDevice device, Listener listener) {
        String route = "this phone's speaker";
        AudioDeviceInfo preferred = null;
        AudioManager manager = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        String address = null;
        try {
            address = device == null ? null : device.getAddress();
        } catch (SecurityException ignored) {
        }
        if (manager != null) {
            try {
                for (AudioDeviceInfo output : manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                    if (output.getType() != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) {
                        continue;
                    }
                    if (address == null || (Build.VERSION.SDK_INT >= 28 && address.equals(output.getAddress()))) {
                        preferred = output;
                        CharSequence name = output.getProductName();
                        route = name == null || name.length() == 0 ? "Bluetooth A2DP route" : name.toString();
                        break;
                    }
                }
            } catch (SecurityException ignored) {
            }
            if (preferred == null && address != null) {
                route = "this phone's speaker (no A2DP route to this device)";
            }
        }
        short[] samples = TonePlayer.render();
        try {
            AudioTrack track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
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
            releaseLater(track);
        } catch (RuntimeException e) {
            listener.onAudioLog("Test tone could not play: " + e.getMessage());
            return "no audio route (playback failed)";
        }
        return route;
    }

    /** Releases the track once the jingle has finished; static mode keeps samples off the heap. */
    private void releaseLater(final AudioTrack track) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(TonePlayer.durationMs() + 300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                try {
                    track.stop();
                } catch (IllegalStateException ignored) {
                }
                track.release();
            }
        }, "test-tone-release").start();
    }
}
