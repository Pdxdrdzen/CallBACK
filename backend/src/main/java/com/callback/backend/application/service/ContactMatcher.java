package com.callback.backend.application.service;

import com.callback.backend.common.phone.PhoneNumbers;
import com.callback.backend.infrastructure.persistence.entity.ContactEntity;
import com.callback.backend.infrastructure.persistence.repository.ContactJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * Dopasowuje nadawcę zdarzenia (numer z SMS-a albo połączenia) do kontaktu użytkownika.
 * Numer nadawcy jest normalizowany tak samo jak numery kontaktów przy zapisie, więc
 * „+48 600 100 200” z telefonu trafi w kontakt zapisany jako „600100200”.
 *
 * <p>Krok potoku, który szuka kontaktu nadawcy, powinien korzystać z tej klasy zamiast
 * pytać repozytorium surowym napisem.
 */
@Service
@RequiredArgsConstructor
public class ContactMatcher {

    private final ContactJpaRepository contactRepository;

    public Optional<ContactEntity> findBySender(UUID userId, String sender) {
        return PhoneNumbers.toE164(sender)
                .flatMap(number -> contactRepository.findByUserIdAndPhoneNumber(userId, number));
    }
}