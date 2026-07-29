# Архитектура iOS приложения "BigBattery Husky 2"

## 1. Общая информация

- **Bundle ID**: `com.bigbattery.app`
- **Version**: 1.4.1 (Build 50)
- **iOS**: 14.0+
- **Язык**: Swift
- **UI Framework**: UIKit (не SwiftUI)
- **Архитектура**: MVC + MVVM элементы
- **Реактивность**: RxSwift 6.7.0

---

## 2. Структура проекта

```
Re-Branded App/
├── Zetara/                          # Framework для BLE
│   └── Sources/
│       ├── ZetaraManager.swift      # Главный BLE менеджер (1321 строк)
│       ├── Data.swift               # Модели BMS данных
│       ├── ControlData.swift        # Протоколы настроек
│       ├── ProtocolDataManager.swift
│       └── Configuration.swift
│
├── BatteryMonitorBL/                # Основное приложение
│   ├── Controllers/
│   │   ├── HomeViewController.swift       # Главный экран (652 строк)
│   │   ├── ConnectivityViewController.swift # BLE сканирование
│   │   ├── SettingsViewController.swift   # Настройки (1004 строк)
│   │   ├── DiagnosticsViewController.swift # Диагностика
│   │   └── DetailsViewController.swift
│   │
│   └── Views/
│       ├── SettingItemView.swift          # Карточка настройки
│       ├── ConnectionStatusBanner.swift   # Баннер статуса
│       ├── HeaderLogoView.swift           # Логотип
│       └── ...
│
├── Podfile
└── BatteryMonitorBL.xcworkspace
```

---

## 3. Ключевые зависимости

```ruby
pod 'RxSwift', '~> 6.7.0'
pod 'RxCocoa', '~> 6.7.0'
pod 'RxBluetoothKit2', '~> 6.6.0'  # BLE библиотека
pod 'SnapKit', '~> 5.7.0'          # Auto Layout
pod 'UICircleProgressView', '0.6.1'
pod 'R.swift', '~> 7.2.0'
```

---

## 4. BLE архитектура

### UUID конфигурация

```swift
// Version 1 (Legacy)
Service:  1000
  Write:  1001
  Notify: 1002

// Version 2 (Current)
Service:  1006
  Write:  1008
  Notify: 1007
```

### ZetaraManager (Singleton)

- Управление BLE подключением
- Auto-reconnect механизм
- Health monitoring (каждые 3 сек)
- Request Queue (интервал 500ms)

---

## 5. Экран Settings (SettingsViewController)

### Элементы UI:

1. **ConnectionStatusBanner** - статус подключения
2. **Module ID** (SettingItemView) - выбор 1-16
3. **CAN Protocol** (SettingItemView) - выбор протокола
4. **RS485 Protocol** (SettingItemView) - выбор протокола
5. **Save Button** - сохранение настроек
6. **Auto-Reconnect Toggle**
7. **App Version**

### Ключевая логика:

- **Module ID = 1**: CAN и RS485 активны
- **Module ID = 2-16**: CAN и RS485 заблокированы
- **Save**: показывает диалог подтверждения
- **После Save**: батарея перезагружается

### BLE команды:

```swift
getModuleId = 0x02
setModuleId = 0x07
getRS485    = 0x03
setRS485    = 0x05
getCAN      = 0x04
setCAN      = 0x06
```

---

## 6. Data Models

### BMSData

```swift
struct BMSData {
    var voltage: Float
    var current: Float
    var cellVoltages: [Float]
    var cellTemps: [Int8]
    var tempPCB: Int8
    var soc: Int
    var soh: Int
    var status: Status
    var cellCount: Int
}
```

### ControlData

```swift
struct ModuleIdControlData {
    let moduleId: Int  // 1-16
    func otherProtocolsEnabled() -> Bool {
        moduleId == 1
    }
}

struct RS485ControlData {
    let selectedIndex: Int
    let protocols: [[UInt8]]
}

struct CANControlData {
    let selectedIndex: Int
    let protocols: [[UInt8]]
}
```

---

## 7. Особенности реализации

### Auto-Reconnect (Build 38-40)

- Сохранение UUID в UserDefaults
- Health monitor каждые 3 сек
- Автоматическое переподключение при разрыве

### Request Queue

- Минимальный интервал: 500ms
- Последовательная отправка команд
- Предотвращение перегрузки BLE

### Disconnect Handler

- Слушает событие отключения при Save
- Показывает сообщение "Battery Restarting"
- Предлагает переподключиться
