# TODO

## ~~1. BUG: CAN/RS485 cards clickable when disabled (ID != 1)~~ DONE
## ~~2. Bottom text not updated per Figma~~ DONE

## 3. Auto-reconnect (BLE) when device returns from far distance
- iOS реализация: `ZetaraManager.swift` — 3-уровневая система
- Нужно реализовать аналог для Android (FastBleLib)
- **Уровень 1:** При disconnect сохранять MAC-адрес, запускать persistent reconnect
- **Уровень 2:** Health monitor (периодическая проверка состояния)
- **Уровень 3:** Проверка при возврате на экран (onResume)
- iOS reference: `/Users/evgeniydoronin/Projects/Customers/bigBattery/apps/src/Re-Branded App/Zetara/Sources/ZetaraManager.swift`
