-- P1-19: imię do powitania na ekranie Start. Konta sprzed tej migracji mają NULL.
ALTER TABLE users ADD COLUMN first_name VARCHAR(50);
