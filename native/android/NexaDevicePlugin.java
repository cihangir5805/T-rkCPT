package com.turkcpt.app;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

@CapacitorPlugin(
    name = "NexaDevice",
    permissions = {
        @Permission(alias = "microphone", strings = { Manifest.permission.RECORD_AUDIO })
    }
)
public class NexaDevicePlugin extends Plugin {
    private SpeechRecognizer recognizer;
    private PluginCall pendingListenCall;
    private TextToSpeech textToSpeech;

    @PluginMethod
    public void listen(PluginCall call) {
        if (!SpeechRecognizer.isRecognitionAvailable(getContext())) {
            call.reject("Bu Android cihazında sistem ses tanıma hizmeti bulunamadı.");
            return;
        }
        if (getPermissionState("microphone") != com.getcapacitor.PermissionState.GRANTED) {
            requestPermissionForAlias("microphone", call, "microphonePermissionCallback");
            return;
        }
        startListening(call);
    }

    @PermissionCallback
    private void microphonePermissionCallback(PluginCall call) {
        if (getPermissionState("microphone") == com.getcapacitor.PermissionState.GRANTED) {
            startListening(call);
        } else {
            call.reject("Mikrofon izni verilmedi. İzin olmadan ses dinlenmez.");
        }
    }

    private void startListening(PluginCall call) {
        stopRecognizer(true);
        try {
            pendingListenCall = call;
            recognizer = SpeechRecognizer.createSpeechRecognizer(getContext());
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle params) {}
                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}

                @Override
                public void onError(int error) {
                    PluginCall active = pendingListenCall;
                    pendingListenCall = null;
                    stopRecognizer(false);
                    if (active != null) {
                        String message = error == SpeechRecognizer.ERROR_NO_MATCH
                            ? "Konuşma anlaşılamadı. Tekrar deneyebilirsin."
                            : error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                                ? "Ses algılanmadı. Tekrar deneyebilirsin."
                                : "Ses tanıma başarısız oldu (kod " + error + ").";
                        active.reject(message);
                    }
                }

                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String spoken = matches != null && !matches.isEmpty() ? matches.get(0) : "";
                    PluginCall active = pendingListenCall;
                    pendingListenCall = null;
                    stopRecognizer(false);
                    if (active != null && !spoken.trim().isEmpty()) {
                        JSObject result = new JSObject();
                        result.put("text", spoken.trim());
                        active.resolve(result);
                    } else if (active != null) {
                        active.reject("Konuşma metne dönüştürülemedi.");
                    }
                }

                @Override public void onPartialResults(Bundle partialResults) {}
                @Override public void onEvent(int eventType, Bundle params) {}
            });

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "tr-TR");
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            recognizer.startListening(intent);
        } catch (Exception ex) {
            PluginCall active = pendingListenCall;
            pendingListenCall = null;
            stopRecognizer(false);
            if (active != null) active.reject("Mikrofon başlatılamadı: " + ex.getMessage());
        }
    }

    @PluginMethod
    public void stopListening(PluginCall call) {
        stopRecognizer(true);
        call.resolve();
    }

    private void stopRecognizer(boolean rejectPending) {
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception ignored) {}
            try { recognizer.destroy(); } catch (Exception ignored) {}
            recognizer = null;
        }
        if (rejectPending && pendingListenCall != null) {
            PluginCall active = pendingListenCall;
            pendingListenCall = null;
            active.reject("Ses dinleme kullanıcı tarafından durduruldu.");
        }
    }

    @PluginMethod
    public void speak(PluginCall call) {
        String text = call.getString("text", "");
        if (text == null || text.trim().isEmpty()) {
            call.reject("Seslendirilecek metin boş.");
            return;
        }
        if (text.length() > 12000) text = text.substring(0, 12000);
        final String content = text;
        try {
            if (textToSpeech == null) {
                textToSpeech = new TextToSpeech(getContext(), status -> {
                    if (status == TextToSpeech.SUCCESS) {
                        speakText(call, content);
                    } else {
                        call.reject("Android Türkçe ses motoru başlatılamadı.");
                    }
                });
            } else {
                speakText(call, content);
            }
        } catch (Exception ex) {
            call.reject("Sesli yanıt başlatılamadı: " + ex.getMessage());
        }
    }

    private void speakText(PluginCall call, String content) {
        if (textToSpeech == null) {
            call.reject("Android ses motoru hazır değil.");
            return;
        }
        try {
            int language = textToSpeech.setLanguage(new Locale("tr", "TR"));
            if (language == TextToSpeech.LANG_MISSING_DATA || language == TextToSpeech.LANG_NOT_SUPPORTED) {
                textToSpeech.setLanguage(Locale.getDefault());
            }
            String utteranceId = UUID.randomUUID().toString();
            textToSpeech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) {
                    if (utteranceId.equals(id)) call.resolve();
                }
                @Override public void onError(String id) {
                    if (utteranceId.equals(id)) call.reject("Sesli yanıt okunamadı.");
                }
            });
            int result = textToSpeech.speak(content, TextToSpeech.QUEUE_FLUSH, null, utteranceId);
            if (result == TextToSpeech.ERROR) call.reject("Ses motoru metni okuyamadı.");
        } catch (Exception ex) {
            call.reject("Sesli yanıt hatası: " + ex.getMessage());
        }
    }

    @PluginMethod
    public void stopSpeaking(PluginCall call) {
        try {
            if (textToSpeech != null) textToSpeech.stop();
            call.resolve();
        } catch (Exception ex) {
            call.reject("Sesli yanıt durdurulamadı: " + ex.getMessage());
        }
    }

    @PluginMethod
    public void openDialer(PluginCall call) {
        String number = call.getString("number", "");
        if (number == null) number = "";
        number = number.replaceAll("[^0-9+*#]", "");
        try {
            Intent intent = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number)));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception ex) {
            call.reject("Telefon uygulaması açılamadı: " + ex.getMessage());
        }
    }

    @PluginMethod
    public void composeSms(PluginCall call) {
        String number = call.getString("number", "");
        String body = call.getString("body", "");
        if (number == null) number = "";
        if (body == null) body = "";
        number = number.replaceAll("[^0-9+*#]", "");
        if (body.length() > 2000) body = body.substring(0, 2000);
        try {
            Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)));
            intent.putExtra("sms_body", body);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception ex) {
            call.reject("Mesaj uygulaması açılamadı: " + ex.getMessage());
        }
    }

    @PluginMethod
    public void openApp(PluginCall call) {
        String packageName = call.getString("packageName", "");
        if (packageName == null) packageName = "";
        String[] allowed = {
            "com.google.android.youtube",
            "com.whatsapp",
            "com.instagram.android",
            "com.android.chrome",
            "com.spotify.music",
            "com.google.android.apps.maps",
            "com.lemon.lvoverseas",
            "com.camerasideas.instashot",
            "com.android.settings"
        };
        boolean permitted = false;
        for (String item : allowed) if (item.equals(packageName)) permitted = true;
        if (!permitted) {
            call.reject("Bu uygulama Nexa'nın güvenli açma listesinde bulunmuyor.");
            return;
        }
        try {
            Intent intent = getContext().getPackageManager().getLaunchIntentForPackage(packageName);
            if (intent == null) {
                call.reject("Bu uygulama telefonda yüklü değil.");
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(intent);
            call.resolve();
        } catch (Exception ex) {
            call.reject("Uygulama açılamadı: " + ex.getMessage());
        }
    }

    @PluginMethod
    public void adjustVolume(PluginCall call) {
        String direction = call.getString("direction", "down");
        try {
            AudioManager audio = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
            if (audio == null) throw new IllegalStateException("Ses hizmeti bulunamadı.");
            int adjustment = "up".equalsIgnoreCase(direction)
                ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, adjustment, AudioManager.FLAG_SHOW_UI);
            call.resolve();
        } catch (Exception ex) {
            call.reject("Ses düzeyi değiştirilemedi: " + ex.getMessage());
        }
    }
}
