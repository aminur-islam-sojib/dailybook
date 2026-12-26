# DailyBook

A fast, minimal Android app to track your daily expenses and income across cash, card, bKash, and Nagad.

DailyBook is built to stay clean and lightweight, with a target app size of around 1 MB so it runs smoothly on any phone.

## Features

- **Daily expense tracking:** record what you spend each day in a few taps.
- **Income tracking:** log your earnings alongside your expenses.
- **Multiple payment methods:** Cash, Card, bKash, and Nagad.
- **Minimal UI:** a simple, distraction-free interface that is easy to use every day.
- **Backup and restore:**
  - Manual backup whenever you tap Backup.
  - Automatic backup every 7 or 15 days.
  - Backups are saved to a folder you choose on your device.

## Tech Stack

- Kotlin
- Android (native)

## Project Structure

```
dailybook/
├── Native/    # Native Android project files
├── kotlin/    # Kotlin source code
└── docs/      # Project documentation (PRD, ADRs)
```

## Getting Started

1. Clone the repository:
   ```bash
   git clone https://github.com/aminur-islam-sojib/dailybook.git
   ```
2. Open the project in Android Studio.
3. Let Gradle sync, then run the app on an emulator or a physical device.

## Documentation

Product requirements and architecture decisions are in the [`docs`](./docs) folder.

## Author

Built by [Aminur Islam Sojib](https://github.com/aminur-islam-sojib). 

## Design Inspiration

The design idea for DailyBook is inspired by **Coin Pie**.
