# Проект на E/R модел и релационна схема

**Статус:** реализиран в [`V1__create_schema.sql`](../src/main/resources/db/migration/V1__create_schema.sql)

**СУБД:** PostgreSQL

Този документ уточнява началната схема от [проектното предложение](../dodo_phase_1.tex). Класовете се свързват директно с таблиците чрез Hibernate. Схемата се създава от миграции (Flyway), а при стартиране Hibernate проверява дали класовете ѝ съответстват.

## E/R модел

```mermaid
erDiagram
    PARKING_LOT ||--o{ ZONE : contains
    ZONE ||--o{ PARKING_SPOT : contains
    PARKING_LOT ||--o| TARIFF : offers
    PARKING_SPOT ||--o{ PARKING_SESSION : hosts
    VEHICLE ||--o{ PARKING_SESSION : has
    TARIFF ||--|{ TARIFF_VERSION : has
    TARIFF_VERSION ||--o{ PARKING_SESSION : applies_to
    PARKING_SESSION ||--o{ PAYMENT : has
    USER_ACCOUNT o|--o{ VEHICLE : owns
    USER_ACCOUNT ||--o{ DEVICE_SIGN_IN : keeps
    USER_ACCOUNT ||--o{ SUBSCRIPTION : has
    PARKING_LOT ||--o{ SUBSCRIPTION : covers
    USER_ACCOUNT ||--o{ RESERVATION : makes
    PARKING_SPOT ||--o{ RESERVATION : reserved_for
    PARKING_SESSION o|--o{ RECOGNITION_EVENT : records
    PARKING_LOT ||--o{ CAMERA : has
    PARKING_LOT o|--o{ RECOGNITION_EVENT : at
    PAYMENT o|--o{ PAYMENT : corrects
    PARKING_SESSION ||--o{ EXIT_CORRECTION : charged_by_mistake
    PARKING_SESSION ||--o{ EXIT_CORRECTION : actually_left
    PAYMENT o|--o{ EXIT_CORRECTION : refunds
    EXIT_CORRECTION o|--o{ DEBT : leaves
    PAYMENT o|--o{ DEBT : collects

    PARKING_LOT {
        uuid id PK
        string name
        string client_id
        string address
        string time_zone
        float latitude
        float longitude
        int entrance_row
        int entrance_column
    }
    DEVICE_SIGN_IN {
        uuid id PK
        uuid user_id FK
        string token_hash
        instant expires_at
    }
    ZONE {
        uuid id PK
        uuid lot_id FK
        string name
    }
    PARKING_SPOT {
        uuid id PK
        uuid zone_id FK
        string code
        string type
        string state
        int map_row
        int map_column
    }
    VEHICLE {
        uuid id PK
        string plate_number UK
        uuid owner_user_id FK
    }
    PARKING_SESSION {
        uuid id PK
        uuid spot_id FK
        uuid vehicle_id FK
        uuid tariff_version_id FK
        string pricing
        numeric penalty_multiplier
        string status
        timestamptz entry_time
        timestamptz exit_time
        numeric total_amount
        boolean spot_check_pending
    }
    TARIFF {
        uuid id PK
        uuid lot_id FK
        string name
        string type
    }
    TARIFF_VERSION {
        uuid id PK
        uuid tariff_id FK
        timestamptz valid_from
        numeric rate
    }
    PAYMENT {
        uuid id PK
        uuid session_id FK
        uuid corrects_payment_id FK
        string kind
        string status
        numeric amount
        string provider_ref
        string idempotency_key UK
        timestamptz created_at
        timestamptz paid_at
    }
    USER_ACCOUNT {
        uuid id PK
        string name
        string email UK
        string role
        string password_hash
    }
    SUBSCRIPTION {
        uuid id PK
        uuid user_id FK
        uuid lot_id FK
        date start_date
        date end_date
    }
    RESERVATION {
        uuid id PK
        uuid user_id FK
        uuid spot_id FK
        string kind
        string billing
        timestamptz start_time
        timestamptz end_time
        string status
    }
    CAMERA {
        uuid id PK
        uuid lot_id FK
        string name
        string direction
        string source_kind
        string source_address
        boolean switched_on
    }
    RECOGNITION_EVENT {
        uuid id PK
        uuid lot_id FK
        uuid session_id FK
        string plate_read
        string plate_matched
        string match_type
        int confidence
        timestamptz captured_at
    }
    EXIT_CORRECTION {
        uuid id PK
        uuid charged_session_id FK
        uuid actual_session_id FK
        uuid refund_payment_id FK
        string status
        timestamptz detected_at
        timestamptz resolved_at
    }
    DEBT {
        uuid id PK
        string plate_number
        numeric amount
        uuid correction_id FK
        uuid collected_by_payment_id FK
    }
```

Връзката от `RECOGNITION_EVENT` към `PARKING_SESSION` е незадължителна: разпознат кадър може да бъде записан и когато системата не успее да свърже прочетения номер със сесия. Една сесия може да има множество събития за разпознаване, например при повторен опит.

## Таблици и полета

| Таблица | Полета и предназначение |
| --- | --- |
| `parking_lot` | `id` (PK), `name`, `client_id` (nullable), `address` (nullable), `time_zone`, `entrance_row` и `entrance_column` (nullable). Паркинг обект. Входът е клетка от картата и липсва, докато никой не я е подредил. `client_id` обозначава клиента на инсталацията; отделен клиентски регистър не се планира, тъй като клиентите са изолирани в отделни инстанции. `time_zone` определя кой ден е „днес“ за абонаментите. |
| `zone` | `id` (PK), `lot_id` (FK → `parking_lot.id`), `name`. Зона в паркинг. |
| `parking_spot` | `id` (PK), `zone_id` (FK → `zone.id`), `code`, `type`, `state`, `map_row` и `map_column` (nullable). Паркомясто; редът и колоната са клетката му на картата; типовете включват стандартно и EV, съхраненото състояние е свободно, заето или извън експлоатация. „Резервирано“ се извежда от активните резервации (виж по-долу). |
| `vehicle` | `id` (PK), `plate_number`, `owner_user_id` (nullable FK → `user_account.id`). Номерът е уникален; собственикът може да не е регистриран. |
| `parking_session` | `id` (PK), `spot_id` (FK → `parking_spot.id`), `vehicle_id` (FK → `vehicle.id`), `tariff_version_id` (FK → `tariff_version.id`), `pricing`, `penalty_multiplier` (nullable), `status`, `entry_time`, `exit_time` (nullable), `total_amount` (nullable до изчисляване), `spot_check_pending`. Една сесия от вход до изход. `spot_check_pending` показва, че операторът още трябва да потвърди, че мястото е празно. |
| `tariff` | `id` (PK), `lot_id` (FK → `parking_lot.id`, уникален), `name`, `type`. Тарифата на паркинга; засега всеки паркинг има една. |
| `tariff_version` | `id` (PK), `tariff_id` (FK → `tariff.id`), `valid_from`, `rate`. Цена, която важи от началната дата `valid_from`. |
| `payment` | `id` (PK), `session_id` (FK → `parking_session.id`), `corrects_payment_id` (nullable FK → `payment.id`), `kind`, `status`, `amount`, `provider_ref` (nullable), `idempotency_key`, `created_at`, `paid_at` (nullable). Плащане или възстановяване. `provider_ref` е номерът на транзакцията при банката или платежния оператор; данни на карти не се съхраняват. |
| `user_account` | `id` (PK), `name`, `email`, `role`, `password_hash` (nullable). Регистриран потребител и неговата роля. Имейлът се пази с малки букви. Без парола потребителят не може да влиза в системата. |
| `subscription` | `id` (PK), `user_id` (FK → `user_account.id`), `lot_id` (FK → `parking_lot.id`), `start_date`, `end_date`. Месечен абонамент за клиент и паркинг. `end_date` е първият ден, който вече не е покрит. |
| `reservation` | `id` (PK), `user_id` (FK → `user_account.id`), `spot_id` (FK → `parking_spot.id`), `kind`, `billing` (nullable, само за постоянна), `start_time`, `end_time` (nullable за постоянна резервация), `status`. Временна или постоянна резервация. |
| `camera` | `id` (PK), `lot_id` (FK → `parking_lot.id`), `name`, `direction`, `source_kind`, `source_address`, `switched_on`. Камера на вход или изход. Източникът може да се сменя, докато системата работи. Името е уникално в паркинга. |
| `recognition_event` | `id` (PK), `lot_id` (nullable FK → `parking_lot.id`), `session_id` (nullable FK → `parking_session.id`), `plate_read`, `plate_matched` (nullable), `match_type`, `confidence` (nullable), `captured_at`. Номерът, прочетен на изхода, номерът, с който е съпоставен, и начинът на съпоставяне. `confidence` е увереността на камерата от 0 до 100 и липсва, когато номерът е въведен от човек. |
| `debt` | `id` (PK), `plate_number`, `amount`, `correction_id` (nullable FK → `exit_correction.id`), `collected_by_payment_id` (nullable FK → `payment.id`). Недоплатена сума. Дължи се, докато не бъде събрана с плащане при следващо посещение. |
| `exit_correction` | `id` (PK), `charged_session_id` (FK → `parking_session.id`), `actual_session_id` (FK → `parking_session.id`), `refund_payment_id` (nullable FK → `payment.id`), `status`, `detected_at`, `resolved_at` (nullable). Случай, в който при изход е таксувана сесията на друг автомобил. |

`PK` означава първичен ключ, `FK` — външен ключ, а `UK` — уникално ограничение. Всяка таблица има и колона `version`, чрез която Hibernate не позволява две транзакции да презапишат промените си.

## Ограничения за цялостност

- Уникалност на `vehicle.plate_number` и `user_account.email`.
- Уникалност на `zone.name` в рамките на паркинг и на `parking_spot.code` в рамките на зона.
- `exit_time` е зададен точно когато сесията е `CLOSED` и не е преди `entry_time`.
- Абонаментите на един потребител за един паркинг не се застъпват (exclusion constraint).
- Уникалност на `tariff_version (tariff_id, valid_from)` и на `payment.idempotency_key`.
- Частичен уникален индекс върху `payment.session_id` за редовете с `kind = 'CHARGE'` и `status IN ('PENDING', 'SUCCEEDED')`, за да не се таксува една сесия два пъти.
- Частичен уникален индекс върху `parking_session.spot_id` за редовете със `status <> 'CLOSED'`, така че мястото да няма повече от една отворена сесия.
- По същия начин има частичен уникален индекс върху `parking_session.vehicle_id` за отворени сесии, за да не се отвори едновременно втора сесия за същото превозно средство.
- `reservation.end_time` е задължителен за временна резервация и трябва да е след `reservation.start_time`; при постоянна може да е `NULL` (безсрочна). Активни и използвани резервации за едно място не могат да се застъпват. Това се налага с exclusion constraint върху `spot_id` и `tstzrange(start_time, end_time)`; `NULL` за край означава безкраен диапазон, така че едно ограничение покрива и двата вида.
- Паричните стойности са неотрицателни, а сумите на плащанията и задълженията са положителни.
- Външните ключове към сесии, плащания и исторически данни използват `ON DELETE RESTRICT`, за да не се изтриват записи с финансова или оперативна история.

## Приети решения

### Плащане и изход

Изходът преминава през състоянията `ACTIVE → AWAITING_PAYMENT → PAID → CLOSED`.

1. При разпознаване на изхода се изчислява сумата, сесията става `AWAITING_PAYMENT` и се записва плащане `PENDING` с ключ за идемпотентност.
2. Таксуването при платежния оператор се извършва извън транзакцията в базата, защото тя не може да отмени банкова операция.
3. При успех в една транзакция плащането става `SUCCEEDED`, а сесията `PAID`. При отказ плащането става `FAILED`, сесията остава `AWAITING_PAYMENT`, мястото остава заето и шофьорът може да опита отново.
4. Бариерата се отваря след потвърждаването на транзакцията. След излизането сесията става `CLOSED`, записва се `exit_time` и мястото се освобождава.

Ако връзката прекъсне и резултатът от таксуването е неизвестен, той се проверява при оператора със същия ключ, вместо да се таксува повторно.

### Заделяне и пренареждане на места

- Системата заделя конкретно място при вход. Ако автомобилът е на друго място и не може да бъде преместен, операторът прехвърля сесията към действителното място, а първоначалното се освобождава.
- Ако така е заето място с временна резервация, резервацията се премества на друго свободно място от същия тип в паркинга.
- Местата с постоянна резервация са защитени: показват се като заети, не се заделят автоматично и не участват в пренареждането.
- Заделянето и пренареждането заключват засегнатите редове в `parking_spot` в една транзакция. При вход се използва `FOR UPDATE SKIP LOCKED`, така че два едновременно пристигащи автомобила не получават едно и също място.

### Резервации

`Reservation` е абстрактен клас с два наследника:

| Клас | `kind` | За кого | Поведение |
| --- | --- | --- | --- |
| `TemporaryReservation` | `TEMPORARY` | клиенти | Има начало и край. Мястото може да бъде сменено с равностойно. |
| `PermanentReservation` | `PERMANENT` | ръководители и титуляри на места | Има начало и по избор край. Мястото е фиксирано. |

„Резервирано“ не се съхранява в `parking_spot.state`, за да не се разминава с таблицата `reservation`. Място с резервация се дава само на нейния титуляр. Временната резервация задържа мястото от 15 минути преди началото и отпада, ако титулярят не дойде до 30 минути след него; двата срока са начални стойности и се настройват.

### Грешно разпознат номер при изход

1. Търси се точно съвпадение сред отворените сесии, тоест сред автомобилите, които в момента са в паркинга.
2. Ако няма, избира се отворената сесия с най-близък номер (разстояние на Левенщайн) и съпоставянето се записва като `CLOSEST`. При равенство или разлика над два знака решава операторът.
3. След изход по близко съвпадение мястото не се освобождава автоматично, докато операторът не потвърди, че е празно: ако съвпадението е грешно, другият автомобил все още е там.
4. Ако се окаже, че е таксувана чужда сесия, излезлият автомобил не се спира. Записва се `exit_correction`, плащането се прехвърля към действителната му сесия и разликата се урежда със собственика чрез банката, с която е платил, по `provider_ref`.
5. Погрешно затворената сесия се отваря отново с първоначалния час на вход и нейният шофьор минава през обичайно плащане и изход.

### Тарифи

Промяната на цена създава нов ред в `tariff_version` с начална дата; съществуващите версии не се редактират. При вход се избира версията с най-късно `valid_from`, което не е след часа на вход, и сесията я запазва до края. Тарифите се управляват от администратор в базата данни, а не чрез променливи на средата.

### Уреждане на разликата при грешно таксуване

Ако погрешно таксуваният автомобил е платил повече от дължимото, разликата се възстановява чрез банката. Ако е платил по-малко, разликата се записва като задължение към регистрационния номер (`debt`) и се добавя към сумата при следващия му изход, защото банката обикновено не позволява допълнително таксуване без съгласие.

### Чужд автомобил на постоянно място

Ако автомобилът не може да бъде преместен, сесията му се прехвърля към мястото и се таксува с наказателна тарифа: нормалната цена, умножена по коефициент (начална стойност 2). Титулярят получава друго свободно място за това посещение, първо в същата зона, при своите обичайни условия.

### Абонаменти и титуляри

- В първата версия има само месечни абонаменти. Зареждането на електромобили остава за по-късно.
- Постоянната резервация е безплатна за ръководители (`FREE`) или изисква активен абонамент (`SUBSCRIPTION`).
- Потребител може да регистрира няколко автомобила, но само един от тях едновременно е покрит. Останалите плащат нормална тарифа.

### Допустими стойности

| Поле | Стойности |
| --- | --- |
| `parking_spot.state` | `FREE`, `OCCUPIED`, `OUT_OF_SERVICE` |
| `parking_session.pricing` | `NORMAL`, `COVERED`, `PENALTY` |
| `tariff.type` | `HOURLY`, `DAILY`, `FLAT_RATE` |
| `parking_session.status` | `ACTIVE`, `AWAITING_PAYMENT`, `PAID`, `CLOSED` |
| `reservation.kind` | `TEMPORARY`, `PERMANENT` |
| `reservation.billing` | `FREE`, `SUBSCRIPTION` (само за постоянни) |
| `reservation.status` | `ACTIVE`, `USED`, `CANCELLED`, `EXPIRED` |
| `payment.kind` | `CHARGE`, `REFUND` |
| `payment.status` | `PENDING`, `SUCCEEDED`, `FAILED` |
| `camera.direction` | `ENTRY`, `EXIT` |
| `camera.source_kind` | `WEBCAM`, `STREAM`, `FILE`, `YOUTUBE` |
| `recognition_event.match_type` | `EXACT`, `CLOSEST`, `NONE` |
| `exit_correction.status` | `OPEN`, `RESOLVED` |
| `user_account.role` | `DRIVER`, `OPERATOR`, `ADMIN` |

### Регистрационни номера

Номерът се нормализира преди запис и търсене: главни букви, без интервали и тирета, а кирилските букви се заменят със съответните латински (`А В Е К М Н О Р С Т У Х` → `A B E K M H O P C T Y X`). Така един и същ номер не се записва два пъти.
