# START HERE - Android App Testing

Получил логи от тестировщика или сообщение о проблеме? **НАЧНИ ЗДЕСЬ!**

---

## Текущий статус

| Параметр | Значение |
|----------|----------|
| **Текущая версия** | 3.0.10 (versionCode 22) |
| **Статус** | Собран билд для теста, в Google Play **не** залит (последняя опубликованная — 3.0.8 / 20) |
| **Фокус тестирования** | Температуры (Total Temp, Int. Temp., список датчиков), переключение табов |
| **Тестировщик** | Joshua Bojorquez |
| **Последнее обновление** | 2026-07-30 |

---

## Quick Reference - Быстрый доступ

| Что нужно | Где найти |
|-----------|-----------|
| **Инструкция тестирования** | [test-instructions-android.md](test-instructions-android.md) |
| **Архитектура проекта** | [PROJECT_ARCHITECTURE.md](PROJECT_ARCHITECTURE.md) |
| **Логи от тестировщика** | `docs/logs/` |
| **История проблем** | `docs/issue-threads/` |
| **Git правила** | Читай CLAUDE.md в корне проекта |

---

## Как открыть Diagnostics в приложении

Экран Diagnostics **скрытый**. Чтобы открыть:

1. Перейти на экран **Settings**
2. Пролистать вниз — найти **номер версии** приложения
3. **Долго нажать** (удерживать 2 секунды) на текст версии
4. Откроется экран Diagnostics → кнопка **Send Logs**

---

## Получил логи от тестировщика

### Шаг 1: Сохрани логи

```
Куда: docs/logs/
Формат имени: bigbattery_logs_android_YYYYMMDD_HHMMSS.json
```

### Шаг 2: Определи тип задачи

**Это логи ПОСЛЕ тестирования нашего fix?**
- Есть активный Issue Thread для этой проблемы?
- Тестировщик писал "tested new build", "here are logs after update"?

→ **ДА** — используй Validation Workflow (см. ниже)

**Это НОВАЯ проблема?**
- Тестировщик описывает проблему впервые
- Нет Issue Thread для этой проблемы

→ **ДА** — создай новый Issue Thread

### Шаг 3: Анализ логов

В JSON-файле ищи:

**protocolInfo** — данные протоколов:
```json
"protocolInfo": {
  "moduleId": 1,
  "canProtocol": "PYLON",
  "rs485Protocol": "PYLON"
}
```
Если `null` или отсутствует — данные не загрузились.

**events** — события приложения:
```json
"events": [
  {"type": "CONNECTION", "message": "Connected to device", "timestamp": "..."},
  {"type": "DATA_UPDATE", "message": "BMS data received", "timestamp": "..."}
]
```

**bluetoothInfo** — состояние BLE:
```json
"bluetoothInfo": {
  "connectionState": "connected",
  "deviceName": "BB-1234"
}
```

---

## Validation Workflow — Когда тестировщик проверил fix

### 1. Открой Issue Thread

Найди соответствующий файл в `docs/issue-threads/`

### 2. Сравни Expected vs Reality

| Ожидали | Реальность в логах |
|---------|-------------------|
| Module ID загружается | ✅ / ❌ |
| CAN Protocol загружается | ✅ / ❌ |
| RS485 Protocol загружается | ✅ / ❌ |
| Нет "--" на экране | ✅ / ❌ |

### 3. Обнови Issue Thread

Добавь запись:

```markdown
### Test YYYY-MM-DD (Build X.X.X)

**Tester:** Kunj
**Result:** PASS / FAIL / PARTIAL

**Logs:** docs/logs/bigbattery_logs_android_YYYYMMDD_HHMMSS.json

**What worked:**
- ...

**What failed:**
- ...

**Next steps:**
- ...
```

### 4. Определи результат

| Результат | Что делать |
|-----------|-----------|
| **SUCCESS ✅** | Закрыть Issue Thread, мониторить |
| **PARTIAL 🔄** | Обновить план, следующая итерация |
| **FAILED ❌** | Пересмотреть root cause, новый подход |

---

## Известные проблемы (из iOS)

Эти баги были на iOS и могут быть на Android:

| Проблема | Симптом | Где искать в логах |
|----------|---------|-------------------|
| Race condition | Module ID / CAN / RS485 показывает "--" | `protocolInfo` — значения null |
| Auto-reconnect | После потери BLE не переподключается | `events` — нет CONNECTION после DISCONNECTION |
| UUID lost | После kill app не помнит устройство | `bluetoothInfo.deviceName` — пусто |

### Timing в Android

Запросы протоколов отправляются последовательно:
- Module ID → 0ms
- CAN → +600ms
- RS485 → +600ms

Если запрос не успел выполниться до перехода с экрана — данные потеряются.

---

## Issue Threads

### Активные

| ID | Проблема | Status | Последнее обновление |
|----|----------|--------|---------------------|
| THREAD-001 | CAN Protocol не загружается | 🟡 IN PROGRESS | 2026-01-30 |

### Как создать новый Thread

1. Создай файл `docs/issue-threads/THREAD-XXX.md`
2. Используй шаблон ниже
3. Добавь в таблицу выше

**Шаблон:**

```markdown
# THREAD-XXX: [Название проблемы]

## Status: 🔴 ACTIVE / 🟡 IN PROGRESS / 🟢 RESOLVED

## Симптомы
- Что видит пользователь?
- На каком экране?
- Воспроизводится всегда или иногда?

## Root Cause (текущее понимание)
- Что мы думаем является причиной?

## Timeline

### Attempt #1 (YYYY-MM-DD)
**Build:** X.X.X
**Что сделали:** ...
**Результат:** SUCCESS / FAILED / PARTIAL
**Логи:** docs/logs/...

---

## Metrics

| Метрика | До fix | После fix |
|---------|--------|-----------|
| Module ID загружается | ❌ | ✅ |
| CAN загружается | ❌ | ❌ |
```

---

## Структура папки docs/

```
docs/
├── START-HERE.md              ← ТЫ ЗДЕСЬ
├── test-instructions-android.md   ← Инструкция для тестировщика
├── PROJECT_ARCHITECTURE.md    ← Архитектура проекта
├── logs/                      ← Логи от тестировщика
│   └── bigbattery_logs_android_*.json
└── issue-threads/             ← История проблем
    ├── README.md
    └── THREAD-001.md
```

---

## Release Workflow — Выпуск новой версии

### ОБЯЗАТЕЛЬНЫЙ порядок при изменении кода

```
1. Создать ветку → fix/название-X.X.X или feature/название-X.X.X
2. Сделать изменения
3. Обновить версию в build.gradle (versionName + versionCode)
4. Коммит БЕЗ копирайтов
5. Push в ветку
6. Создать PR
7. ЖДАТЬ подтверждения от пользователя
8. После merge — подтянуть изменения в main локально
```

### Пример

```bash
# 1. Создать ветку
git checkout -b fix/protocol-loading-3.0.5

# 2. Внести изменения...

# 3. Обновить версию в app/build.gradle:
#    versionName "3.0.5"
#    versionCode  17

# 4. Коммит (БЕЗ Co-Authored-By!)
git add app/build.gradle app/src/...
git commit -m "fix: описание изменений"

# 5. Push
git push -u origin fix/protocol-loading-3.0.5

# 6. Создать PR
gh pr create --title "fix: описание (vX.X.X)" --body "..."

# 7. СТОП! Ждём подтверждения merge от пользователя

# 8. После merge:
git checkout main
git pull
git branch -d fix/protocol-loading-3.0.5
```

### Версионирование

| Тип изменения | Что менять |
|---------------|------------|
| Bug fix | Patch: 3.0.3 → 3.0.4 |
| Новая функция | Minor: 3.0.x → 3.1.0 |
| Breaking change | Major: 3.x.x → 4.0.0 |

**versionCode** — всегда увеличивать на 1

---

## Напоминания

### Перед коммитом

- ❌ **NO COPYRIGHTS** — не добавлять "Co-Authored-By" или "Generated with Claude Code"
- ❌ **НЕ ПУШИТЬ В MAIN** — только через ветку и PR
- ✅ Документация (.md файлы) — можно пушить в main напрямую
- ✅ Код — **ТОЛЬКО** через ветку и PR
- ✅ Ветка должна содержать **постфикс версии** (например `fix/bug-3.0.5`)

### После merge PR

```bash
git checkout main
git pull
git branch -d <имя-ветки>
```

### После получения логов

1. Сохрани логи в `docs/logs/`
2. Обнови Issue Thread
3. Проанализируй
4. Сообщи результат

### Если застрял

1. Проверь [test-instructions-android.md](test-instructions-android.md)
2. Проверь Issue Threads
3. Спроси пользователя

---

**Последнее обновление:** 2026-07-30
