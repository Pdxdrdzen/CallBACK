-- P2-4: e-maile kont małymi literami; logowanie i rejestracja normalizują adres w kodzie.
-- Konto zmieniane jest tylko wtedy, gdy nie ma już konta z tym samym adresem małymi literami –
-- takie pary (np. „Jan@x.pl” i „jan@x.pl”) zostają bez zmian i wymagają ręcznej decyzji;
-- konto pisane wielkimi literami nie zaloguje się wtedy, dopóki adres nie zostanie poprawiony.
UPDATE users u
SET email = lower(trim(u.email))
WHERE u.email <> lower(trim(u.email))
  AND NOT EXISTS (SELECT 1 FROM users o WHERE o.id <> u.id AND lower(trim(o.email)) = lower(trim(u.email)));
