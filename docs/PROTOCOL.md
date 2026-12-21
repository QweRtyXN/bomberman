# Спецификация сетевого протокола BMBP v1.0 (Bomberman Binary Protocol)

## 1. Общие положения

**BMBP (Bomberman Binary Protocol)** — прикладной бинарный протокол клиент-серверного взаимодействия для многопользовательской сетевой игры Bomberman (1v1 PvP) с поддержкой нескольких одновременных комнат, зрительского режима (Spectator Mode), чатов, таблицы рекордов, достижений и параллельной работы по транспортным протоколам **TCP** и **UDP**.

### 1.1. Сетевые порты по умолчанию
| Назначение | Транспорт | Порт по умолчанию | Сокет Java |
| :--- | :---: | :---: | :--- |
| Основной управляющий и резервный игровой канал | **TCP** | `9000` | `ServerSocket` / `Socket` |
| Высокочастотный real-time канал (ввод и снапшоты мира) | **UDP** | `9001` | `DatagramSocket` |
| Автообнаружение сервера в локальной сети (LAN Discovery) | **UDP Broadcast** | `9002` | `DatagramSocket` (`setBroadcast(true)`) |

### 1.2. Порядок байт и примитивные типы
- Все многобайтовые числа передаются в **сетевом порядке байт (Big-Endian)**.
- Примитивные типы:
  - `uint8` / `int8` — 1 байт;
  - `bool` — `uint8` (`0x00` = `false`, `0x01` = `true`);
  - `uint16` / `int16` — 2 байта, Big-Endian;
  - `uint32` / `int32` — 4 байта, Big-Endian;
  - `int64` — 8 байт, Big-Endian;
  - `float32` — 4 байта, IEEE 754 Big-Endian;
  - `string` — `uint16 byteLen` + `byteLen` байт текста в кодировке `UTF-8`.

---

## 2. Формат кадра (Frame Format)

Каждый пакет (как в TCP, так и в UDP) состоит из **12-байтового заголовка** и полезной нагрузки длиной `PayloadLen` байт:

```text
 0                   1                   2                   3
 0 1 2 3 4 5 6 7 8 9 0 1 2 3 4 5 6 7 8 9 0 1 2 3 4 5 6 7 8 9 0 1
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|         Magic (0x424D)        | Version (0x01)|    MsgType    |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|             Flags             |          PayloadLen           |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                            SeqNum                             |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
|                    Payload (PayloadLen bytes)                 |
+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+-+
```

| Смещение | Размер | Поле | Тип | Описание |
| :---: | :---: | :--- | :--- | :--- |
| `0` | 2 Б | `Magic` | `uint16` | Магическая константа `0x424D` (`"BM"`) для валидации кадра |
| `2` | 1 Б | `Version` | `uint8` | Версия протокола (`0x01`) |
| `3` | 1 Б | `MsgType` | `uint8` | Код типа сообщения (раздел 4) |
| `4` | 2 Б | `Flags` | `uint16` | Битовая маска флагов: `0x0001` = `UDP`, `0x0002` = `SPECTATOR`, `0x0004` = `RELIABLE` |
| `6` | 2 Б | `PayloadLen` | `uint16` | Длина полезной нагрузки в байтах (`0..65535`) |
| `8` | 4 Б | `SeqNum` | `uint32` | Монотонный номер пакета (для защиты от переупорядочивания/дублирования в UDP) |
| `12` | `PayloadLen` | `Payload` | `byte[]` | Полезная нагрузка сообщения |

---

## 3. Транспортные гарантии: TCP vs UDP

### 3.1. Фрейминг в TCP (потоковые сокеты)
Так как TCP передаёт непрерывный поток байт без границ сообщений, чтение из `Socket.getInputStream()` выполняется строго в 2 шага циклического дочитывания (`readFully`):
1. Дочитать ровно **12 байт** заголовка. Проверить `Magic == 0x424D` и `Version == 0x01`.
2. Дочитать ровно **`PayloadLen` байт** тела.
При получении `EOF (-1)` соединение считается закрытым удалённой стороной. Перед закрытием сокета вызываются `shutdownOutput()` / `shutdownInput()`, затем `close()`. Установлен флаг `TCP_NODELAY = true`.

### 3.2. Работа с UDP (датаграммные сокеты)
- Максимальный размер UDP-датаграммы ограничен **1200 байтами** (ниже стандартного Ethernet MTU 1500 байт), чтобы избежать IP-фрагментации.
- Буфер приёма `DatagramSocket` составляет **4096 байт**, чтобы ни одна валидная датаграмма не обрезалась ОС.
- **Привязка UDP к TCP-сессии:** после получения `HELLO_ACK(sessionId, udpToken)` по TCP клиент отправляет по UDP пакет `UDP_BIND(sessionId, udpToken)`. Сервер проверяет токен, запоминает `InetSocketAddress` клиента и отвечает `UDP_BIND_ACK`.
- **Защита от переупорядочивания и дублирования:** для `PLAYER_INPUT` (на сервере) и `WORLD_SNAPSHOT` (на клиенте) сравнивается `SeqNum` с последним принятым номером; пакеты с `seqNum <= lastSeqNum` отбрасываются с увеличением диагностического счётчика `udpDroppedOutOfOrder`.
- **Параллельные режимы работы:** клиент может в любой момент переключиться между `HYBRID_UDP` (управление/чат по TCP + real-time игра по UDP) и `TCP_ONLY` (весь трафик по TCP) через сообщение `SET_TRANSPORT_MODE`. Разные клиенты в одной и той же комнате могут использовать разные режимы одновременно.

---

## 4. Таблица сообщений (Opcodes) и форматы Payload

### 4.1. Сессия, Heartbeat и LAN Discovery (`0x01–0x0A`)

| Код | Название | Напр. | Транспорт | Формат Payload |
| :---: | :--- | :---: | :---: | :--- |
| `0x01` | `HELLO` | C → S | TCP | `uint8 protoVersion`, `uint8 transportMode` (`0=HYBRID_UDP, 1=TCP_ONLY`), `string clientLabel` |
| `0x02` | `HELLO_ACK` | S → C | TCP | `int32 sessionId`, `int64 udpToken`, `uint16 serverUdpPort`, `uint8 tickRateHz` |
| `0x03` | `PING` | C ↔ S | TCP / UDP | `int64 clientTimestampMs` |
| `0x04` | `PONG` | S ↔ C | TCP / UDP | `int64 clientTimestampMs`, `int64 serverTimestampMs` |
| `0x05` | `DISCONNECT` | C ↔ S | TCP | `string reason` |
| `0x06` | `ERROR` | S → C | TCP | `uint16 errorCode`, `string message` |
| `0x07` | `UDP_BIND` | C → S | UDP | `int32 sessionId`, `int64 udpToken` |
| `0x08` | `UDP_BIND_ACK` | S → C | UDP | `int32 sessionId`, `bool accepted` |
| `0x09` | `DISCOVER_REQ` | C → S | UDP Bcast | `int64 nonce` |
| `0x0A` | `DISCOVER_RESP` | S → C | UDP | `int64 nonce`, `string serverName`, `uint16 tcpPort`, `uint16 udpPort`, `uint16 activeRooms`, `uint16 onlinePlayers` |

Коды ошибок `ERROR`: `100` — неверный пакет, `200` — ошибка авторизации, `300` — ошибка комнаты, `400` — превышение лимита частоты (rate limit), `500` — внутренняя ошибка сервера.

### 4.2. Авторизация (`0x10–0x13`)

| Код | Название | Напр. | Транспорт | Формат Payload |
| :---: | :--- | :---: | :---: | :--- |
| `0x10` | `REGISTER_REQ` | C → S | TCP | `string username`, `string password`, `string email` |
| `0x11` | `LOGIN_REQ` | C → S | TCP | `string username`, `string password` |
| `0x12` | `AUTH_RESP` | S → C | TCP | `bool success`, `int32 userId`, `string username`, `string email`, `int32 totalScore`, `int32 wins`, `int32 losses`, `string message` |
| `0x13` | `LOGOUT_REQ` | C → S | TCP | *(пусто, 0 Б)* |

### 4.3. Лобби и управление комнатами (`0x20–0x29`)

| Код | Название | Напр. | Транспорт | Формат Payload |
| :---: | :--- | :---: | :---: | :--- |
| `0x20` | `ROOM_LIST_REQ` | C → S | TCP | *(пусто, 0 Б)* |
| `0x21` | `ROOM_LIST_RESP` | S → C | TCP | `uint16 count`, затем `count` записей: `int32 roomId`, `string roomName`, `uint8 status` (`0=WAITING, 1=PLAYING, 2=FINISHED`), `uint8 playerCount`, `uint8 maxPlayers`, `uint16 spectatorCount`, `uint8 roundsToWin`, `string player1Name`, `string player2Name` |
| `0x22` | `ROOM_CREATE_REQ` | C → S | TCP | `string roomName`, `uint8 roundsToWin` (`1..5`), `uint8 softBlockPercent` (`30..80`) |
| `0x23` | `ROOM_JOIN_REQ` | C → S | TCP | `int32 roomId`, `uint8 role` (`0=PLAYER, 1=SPECTATOR`) |
| `0x24` | `ROOM_LEAVE_REQ` | C → S | TCP | *(пусто, 0 Б)* |
| `0x25` | `ROOM_STATE_PUSH` | S → C | TCP | `int32 roomId`, `string roomName`, `uint8 status`, `uint8 yourRole`, `int8 yourSlot` (`0, 1, -1`), `uint8 roundsToWin`, `string player1Name`, `bool player1Ready`, `string player2Name`, `bool player2Ready`, `uint16 spectatorCount`, затем `spectatorCount × string spectatorName` |
| `0x26` | `PLAYER_READY_REQ` | C → S | TCP | `bool ready` |
| `0x27` | `MATCH_START_PUSH` | S → C | TCP | `int32 roomId`, `uint8 mapWidth`, `uint8 mapHeight`, `uint8 roundsToWin`, `uint8 currentRound`, `string player1Name`, `string player2Name` |
| `0x28` | `ROUND_END_PUSH` | S → C | TCP | `int32 roomId`, `uint8 roundNumber`, `int8 winnerSlot` (`0, 1, -1=DRAW`), `string winnerName`, `uint8 p1RoundsWon`, `uint8 p2RoundsWon`, `int32 p1Score`, `int32 p2Score`, `string reason` |
| `0x29` | `MATCH_END_PUSH` | S → C | TCP | `int32 roomId`, `int8 winnerSlot` (`0, 1, -1=DRAW`), `string winnerName`, `uint8 p1RoundsWon`, `uint8 p2RoundsWon`, `int32 p1Score`, `int32 p2Score`, `string reason` |

### 4.4. Игровой процесс Real-Time (`0x30–0x32`)

| Код | Название | Напр. | Транспорт | Формат Payload |
| :---: | :--- | :---: | :---: | :--- |
| `0x30` | `PLAYER_INPUT` | C → S | **UDP** или TCP | `int32 sessionId`, `int32 roomId`, `uint32 inputTick`, `uint8 inputMask` (`bit0=UP, bit1=DOWN, bit2=LEFT, bit3=RIGHT, bit4=BOMB`) |
| `0x31` | `WORLD_SNAPSHOT` | S → C | **UDP** или TCP | См. подробную структуру ниже |
| `0x32` | `SET_TRANSPORT_MODE` | C → S | TCP | `uint8 transportMode` (`0=HYBRID_UDP, 1=TCP_ONLY`) |

#### Подробная структура `WORLD_SNAPSHOT (0x31)`
1. `int32 roomId`
2. `uint32 serverTick`
3. `uint8 roundNumber`
4. `uint8 roundsToWin`
5. `int32 roundTimeLeftMs`
6. `bool suddenDeathActive`
7. `uint8 mapWidth` (13), `uint8 mapHeight` (11)
8. `byte[mapWidth × mapHeight]` — матрица тайлов (`0 = EMPTY`, `1 = SOLID`, `2 = SOFT`)
9. `uint8 playerCount` (2), далее для каждого игрока (20 Б):
   - `uint8 slot` (`0` или `1`)
   - `float32 x`, `float32 y` (координаты в единицах тайлов)
   - `bool alive`
   - `uint8 roundsWon`
   - `uint8 maxBombs`, `uint8 activeBombs`
   - `uint8 blastRadius`, `uint8 speedLevel`
   - `int32 score`
   - `uint8 facingDir` (`0=UP, 1=DOWN, 2=LEFT, 3=RIGHT`)
10. `uint8 bombCount`, далее для каждой бомбы (6 Б):
    - `uint8 gridX`, `uint8 gridY`, `uint8 ownerSlot`, `uint8 radius`, `uint16 fuseLeftMs`
11. `uint8 flameCount`, далее для каждой клетки пламени (4 Б):
    - `uint8 gridX`, `uint8 gridY`, `uint16 ttlMs`
12. `uint8 bonusCount`, далее для каждого бонуса (3 Б):
    - `uint8 gridX`, `uint8 gridY`, `uint8 bonusType` (`1=EXTRA_BOMB, 2=BLAST_RADIUS, 3=SPEED_UP`)

Обычный размер кадра `WORLD_SNAPSHOT`: **220–450 байт** (гарантированно ниже MTU).

### 4.5. Чат (`0x40–0x41`)

| Код | Название | Напр. | Транспорт | Формат Payload |
| :---: | :--- | :---: | :---: | :--- |
| `0x40` | `CHAT_SEND` | C → S | TCP | `uint8 channel` (`0=GLOBAL, 1=ROOM`), `string text` (1..300 символов) |
| `0x41` | `CHAT_BROADCAST` | S → C | TCP | `uint8 channel`, `int32 roomId`, `string senderName`, `uint8 senderRole` (`0=PLAYER, 1=SPECTATOR, 2=SYSTEM`), `int64 timestampMs`, `string text` |

### 4.6. Рекорды и достижения (`0x50–0x54`)

| Код | Название | Напр. | Транспорт | Формат Payload |
| :---: | :--- | :---: | :---: | :--- |
| `0x50` | `TOP_SCORES_REQ` | C → S | TCP | `uint16 limit` |
| `0x51` | `TOP_SCORES_RESP` | S → C | TCP | `uint16 count`, далее `count` записей: `string username`, `int32 totalScore`, `int32 bestMatchScore`, `int32 wins`, `int32 losses`, `int32 draws`, `int32 blocksDestroyed` |
| `0x52` | `ACHIEVEMENTS_REQ` | C → S | TCP | *(пусто, 0 Б)* |
| `0x53` | `ACHIEVEMENTS_RESP` | S → C | TCP | `uint16 count`, далее `count` записей: `string code`, `string title`, `string description`, `bool unlocked`, `int64 unlockedAtMs` |
| `0x54` | `ACHIEVEMENT_UNLOCKED_PUSH` | S → C | TCP | `string code`, `string title`, `string description`, `int64 unlockedAtMs` |

### Пример реального кадра `PLAYER_INPUT` в HEX (25 байт, Big-Endian)
 
Запрос: `sessionId=1`, `roomId=2`, `inputTick=10`, нажаты `RIGHT | BOMB` (`0x08 | 0x10 = 0x18`), `seqNum=42`:
 
```text
Заголовок (12 Б):
  42 4D          Magic   = 0x424D ("BM")
  01             Version = 1
  30             MsgType = 0x30 (PLAYER_INPUT)
  00 01          Flags   = 0x0001 (UDP)
  00 0D          PayloadLen = 13 байт
  00 00 00 2A    SeqNum  = 42
 
Payload (13 Б):
  00 00 00 01    sessionId = 1
  00 00 00 02    roomId    = 2
  00 00 00 0A    inputTick = 10
  18             inputMask = 0x18 (RIGHT | BOMB)
```
 
> Примечание: запрос `TOP_SCORES_REQ (0x50)` намеренно доступен без предварительной авторизации, чтобы таблицу лидеров можно было просматривать до входа.


---

## 5. Диаграмма жизненного цикла сессии

```text
Клиент                             Сервер (TCP :9000)                Сервер (UDP :9001)
  |                                        |                                 |
  |--- [TCP] HELLO ----------------------->|                                 |
  |<-- [TCP] HELLO_ACK (sid, udpToken) ----|                                 |
  |--- [UDP] UDP_BIND (sid, udpToken) -------------------------------------->|
  |<-- [UDP] UDP_BIND_ACK (accepted=true) -----------------------------------|
  |--- [TCP] LOGIN_REQ / REGISTER_REQ ---->|                                 |
  |<-- [TCP] AUTH_RESP (profile, stats) ---|                                 |
  |--- [TCP] ROOM_CREATE / ROOM_JOIN ----->|                                 |
  |<-- [TCP] ROOM_STATE_PUSH --------------|                                 |
  |--- [TCP] PLAYER_READY_REQ (true) ----->|                                 |
  |<-- [TCP] MATCH_START_PUSH -------------|                                 |
  |                                        |                                 |
  |========= Игровой цикл 30 Гц (UDP в Hybrid, либо TCP в TCP_ONLY) =========|
  |--- [UDP] PLAYER_INPUT (seq++) ------------------------------------------>|
  |<-- [UDP] WORLD_SNAPSHOT (seq++) -----------------------------------------|
  |--- [TCP] CHAT_SEND (параллельно) ----->|                                 |
  |<-- [TCP] CHAT_BROADCAST ---------------|                                 |
  |                                        |                                 |
  |<-- [TCP] ROUND_END_PUSH ---------------|                                 |
  |<-- [TCP] MATCH_END_PUSH ---------------|                                 |
  |<-- [TCP] ACHIEVEMENT_UNLOCKED_PUSH ----|                                 |
  |--- [TCP] DISCONNECT ------------------>|                                 |
```
