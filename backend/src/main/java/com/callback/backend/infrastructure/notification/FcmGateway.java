package com.callback.backend.infrastructure.notification;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Cienka warstwa nad Firebase Admin SDK: jedna wysyłka na jeden token. Oddzielona od logiki, żeby testy
 * mogły ją zastąpić (prawdziwego FCM nie da się wywołać w teście).
 */
@Component
public class FcmGateway {

    public enum Result {
        SENT,
        /** Brak konfiguracji Firebase (pliku z kluczem) – tryb symulacji. */
        DRY_RUN,
        /** Token nieaktualny (aplikacja odinstalowana, dane wyczyszczone) – trzeba go usunąć, ponawianie nic nie da. */
        INVALID_TOKEN
    }

    /** Kody FCM oznaczające trwale zły token, a nie chwilowy błąd. */
    private static final Set<MessagingErrorCode> INVALID_TOKEN_CODES =
            Set.of(MessagingErrorCode.UNREGISTERED, MessagingErrorCode.INVALID_ARGUMENT, MessagingErrorCode.SENDER_ID_MISMATCH);

    /**
     * @throws FcmTemporaryException chwilowy błąd (sieć, limit, niedostępność FCM) – wiadomość warto ponowić
     */
    public Result send(String token, Map<String, String> data, boolean urgent) {
        if (FirebaseApp.getApps().isEmpty()) {
            return Result.DRY_RUN;
        }
        Message message = Message.builder()
                .setToken(token)
                .putAllData(data)
                .setAndroidConfig(AndroidConfig.builder()
                        .setPriority(urgent ? AndroidConfig.Priority.HIGH : AndroidConfig.Priority.NORMAL)
                        .build())
                .build();
        try {
            FirebaseMessaging.getInstance().send(message);
            return Result.SENT;
        } catch (FirebaseMessagingException e) {
            if (INVALID_TOKEN_CODES.contains(e.getMessagingErrorCode())) {
                return Result.INVALID_TOKEN;
            }
            throw new FcmTemporaryException("FCM: " + e.getMessagingErrorCode(), e);
        }
    }

    public static class FcmTemporaryException extends RuntimeException {
        public FcmTemporaryException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}