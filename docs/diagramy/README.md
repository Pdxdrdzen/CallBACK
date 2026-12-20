# Diagramy UML do pracy

Diagramy opisują **projekt** systemu (co i dlaczego), a nie szczegóły kodu. Źródła są w PlantUML (`.puml`), obrazy obok: PNG (200 dpi, do Worda) i SVG (wektor, do skalowania). Styl czarno-biały, bez cieni (`_styl.iuml`).

| Plik | Diagram | Proponowany podpis w pracy |
|---|---|---|
| `01-przypadki-uzycia` | przypadków użycia | Diagram przypadków użycia systemu CallBACK |
| `02-aktywnosc-pierwsze-uruchomienie` | aktywności | Przepływ użytkownika przy pierwszym uruchomieniu aplikacji |
| `03a-aktywnosc-telefon` | aktywności | Obsługa zdarzenia na telefonie, z alarmem lokalnym bez internetu |
| `03b-aktywnosc-serwer` | aktywności | Nadanie priorytetu zdarzeniu na serwerze |
| `03c-aktywnosc-uzytkownik` | aktywności | Reakcja użytkownika na pilne zdarzenie i przypomnienia |
| `04-erd-baza-danych` | związków encji | Schemat bazy danych |
| `05-architektura` | wdrożenia | Architektura systemu i komunikacja między elementami |
| `06-stany-przypomnienia` | maszyny stanów | Cykl życia przypomnienia |
| `07-sekwencja-pilna-wiadomosc` | sekwencji | Pilna wiadomość od kontaktu krytycznego – od SMS-a do potwierdzenia |

## Generowanie obrazów

Potrzebna Java i `plantuml.jar` (Maven Central: `net.sourceforge.plantuml:plantuml`). Graphviz nie jest wymagany – diagramy używają wbudowanego układu `smetana`.

```bash
cd docs/diagramy
java -jar plantuml.jar -tpng -charset UTF-8 0*.puml
java -jar plantuml.jar -tsvg -charset UTF-8 0*.puml
```

Po zmianie w projekcie (np. nowa migracja bazy) trzeba poprawić `.puml` i wygenerować obrazy ponownie.
