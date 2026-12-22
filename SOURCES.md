# Происхождение материалов

В проекте используются авторские пояснения и задания. Пользовательские книги, полные интервью, изображения интерфейсов, исходные аудиофайлы и ключи подписи в дерево проекта не включены.

## Печатные источники и документы

| Материал | Раздел, с которым проводилась сверка |
|---|---|
| Allen Strange, Electronic Music: Systems, Techniques and Controls | Управляющие напряжения, фильтрация, PWM, коммутация и выборка |
| Martin Russ, Sound Synthesis and Sampling, 3rd ed. | Периодические сигналы, гармоники и модуляция |
| Andy Farnell, Designing Sound | Наложение сигналов, фаза, огибающие и построение звукового события |
| Gareth Loy, Musimathics, vol. 2 | Дискретизация, наложение спектров, преобразование Фурье |
| Rick Snoman, Dance Music Manual, 5th ed. | Референсы, частотная маскировка, композиция |
| Mike Senior, Mixing Secrets for the Small Studio | Проверка по референсу, совмещение сигналов и моно |
| Bob Katz, Mastering Audio | Crest factor, уровни, динамика, дизеринг |
| Гретхен Рубин, Хорошие привычки, плохие привычки | Снижение трудности входа, привязка занятия к действию |
| Roland SH-101 Owners & Service Manuals, JUNO-106 OM и Service Manual | Контроль функций модулятора, PWM, VCA, фильтров и хоруса. Сервисные схемы не перенесены в электрическую модель |
| Behringer K-2 MKII Quick Start Guide, Controls | Названия, номера и назначения органов управления и гнёзд. Сигналы внутри программной модели проверяются отдельно |
| Gesaffelstein Interviews, Cris, ред. 18.10.2025 | Индекс по физическим страницам PDF. В частности с. 5, 22, 42, 65, 78–79, 90, 111, 117–119. Есть переводные материалы и неполные транскрипции |

Для сканов использовалось OCR. Оно может путать обозначения. Извлечение всех страниц не заменяет ручную сверку всех схем.

## Оборудование и измерения

- [Roland MC-202 • спецификация](https://support.roland.com/hc/en-us/articles/201962079-MC-202-Technical-Specifications) и [руководство, копия](https://www.cykong.com/Synths/Roland%20MC-202/Files/Roland%20MC-202%20Manual.pdf), Accent и Portamento.
- [Arturia MiniBrute • оригинальная версия](https://downloads.arturia.com/products/minibrute/manual/MINIBRUTE_Manual_EN.pdf). Секции генераторов и арпеджиатора.
- [Akai MAX49](https://cdn.inmusicbrands.com/akai/max49/max49___quickstart_guide___reva_00.pdf_985b837b934f4ccb3f8497ac03c86818.pdf) и [APC40 первого поколения](https://cdn.inmusicbrands.com/akai/attachments/apc40/apc40___quickstart_guide___revd_1_.pdf). Банк назначений Michel авторский.
- [Virus TI • характеристики](https://www.virus.info/virusti/specs) и [руководство семейства TI](https://www.americanmusical.com/media/manuals_rebates/AccessVirusTIManual.pdf). Для полной модели требуется сверка именно TI2 Polar и версии ОС.
- [MFB Synth II • французская расшифровка](https://fr.audiofanzine.com/synthe-analogique/m-f-b/MFB-SYNTH-II/forums/t.332795,mode-d-emploi-francais-du-mfb-synth-ii.html) и [описание Analogue Haven](https://www.analoguehaven.com/mfb/synthII/). Вторичные источники, есть расхождения по ширине импульса.
- [ITU-R BS.1770-5](https://www.itu.int/dms_pubrec/itu-r/rec/bs/R-REC-BS.1770-5-202311-I%21%21PDF-E.pdf) и [EBU Tech 3341](https://tech.ebu.ch/docs/tech/tech3341.pdf). Встроенный расчёт использует коэффициенты 48 кГц для двух каналов, блоки 400 мс, перекрытие 75%, абсолютный порог −70 и относительный −10.
- [Image-Line • Piano roll](https://www.image-line.com/fl-studio-learning/fl-studio-online-manual/html/pianoroll_menu.htm), [аудиозапись](https://www.image-line.com/fl-studio-learning/fl-studio-online-manual/html/recording_audio.htm), [микшер](https://www.image-line.com/fl-studio-learning/fl-studio-online-manual/html/mixer_trackprops.htm), [Wave Candy](https://www.image-line.com/fl-studio-learning-content/fl-studio-online-manual/html/plugins/Wave%20Candy.htm), [компрессия по внешнему сигналу](https://www.image-line.com/fl-studio-news/sidechaining-with-fruity-limiter).

## Интервью

В www/js/x-artists.js каждый урок связан с конкретным источником. Внешние ссылки ведут к интервью и студийным материалам. PDF означает страницу личного экземпляра. Даты указаны там, где их удалось определить. Упражнения являются педагогической интерпретацией и не описывают идентичные настройки автора.

## Воспроизведение анализа

Потребуются FFmpeg, NumPy и SciPy. Помести собственные FLAC за пределами проекта в папку audio. Имена заканчиваются на « - Название.flac» или « – Название.flac». Список названий и выбранный темп находится в tools/records.py. Между разными изданиями возможен сдвиг.

```sh
python3 tools/analyze.py ../audio ../features
python3 tools/records.py ../features www/js/x-records.js
node tests/records.js
```

Сетка опирается на периодичность спектральных атак. Интервалы, совпадающие на уровне двойного темпа, требуют слуховой проверки. При генерации карт используются окна Hann по 500 мс, переходы определяются сравнением средних логарифмических уровней за четыре секунды с каждой стороны, локальные пики интерполируются по трём бинам. Приближённые ноты — ближайшие равномерно темперированные высоты. Ни автоматического распознавания точных партий, ни идентификации конкретного синта по мастеру здесь нет.
