# Руководство по публикации на GitHub и выпуску обновлений

Эта памятка поможет один раз настроить репозиторий и затем выпускать патчи за пару команд так, чтобы у всех пользователей приложение само находило обновление и ставилось поверх старой версии без потери данных.

---

## Шаг 1. Создайте свой ключ подписи (1 раз и навсегда)

> **Важно:** никогда не теряйте этот файл и **никогда не загружайте его в сам репозиторий GitHub** (он уже добавлен в `.gitignore`). Все будущие обновления должны быть подписаны тем же самым ключом, иначе Android откажется ставить обновление поверх старого приложения.

Выполните на своём компьютере:

```bash
keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
```

Придумайте пароль для хранилища и ключа (можно одинаковый) и сохраните `my-upload-key.jks` в надёжном месте (например, в личном облаке или на флешке).

Переведите ключ в строку Base64, чтобы сохранить её в секретах GitHub:
- **macOS / Linux:** `base64 -w 0 my-upload-key.jks` (или `base64 -i my-upload-key.jks | tr -d '\n'`)
- **Windows (PowerShell):**
  ```powershell
  [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path "my-upload-key.jks").Path)) | Set-Clipboard
  ```

---

## Шаг 2. Загрузите проект на GitHub

Создайте новый репозиторий на GitHub и отправьте туда файлы проекта:

```bash
git init
git add .
git commit -m "Initial release"
git branch -M main
git remote add origin https://github.com/ВАШ_НИК/ВАШ_РЕПОЗИТОРИЙ.git
git push -u origin main
```

---

## Шаг 3. Добавьте секреты в настройки GitHub

Откройте ваш репозиторий на GitHub → **Settings → Secrets and variables → Actions → New repository secret** и добавьте 3 секрета:

1. `SIGNING_KEYSTORE_BASE64` — длинная строка Base64 из Шага 1.
2. `STORE_PASSWORD` — пароль от `my-upload-key.jks`.
3. `KEY_PASSWORD` — пароль от ключа `upload`.

---

## Шаг 4. Как выпустить первый релиз и любое следующее обновление

Каждый раз, когда хотите выпустить обновление (например `v1.0.1` или `v1.1.0`):

1. Обновите `CHANGELOG.md` (по желанию) и отправьте правки в `main`:
   ```bash
   git add .
   git commit -m "Патч 1.0.1"
   git push
   ```
2. Поставьте тег новой версии и отправьте его на GitHub:
   ```bash
   git tag v1.0.1
   git push origin v1.0.1
   ```

Через ~2–4 минуты во вкладке **Actions** автоматически пройдут тесты, соберётся подписанный `.apk` с зашитым адресом вашего репозитория и появится готовый **GitHub Release**.

### Как обновятся пользователи?
- У всех, у кого установлена сборка с этого же репозитория, приложение при запуске (или по кнопке *Настройки → Версия и обновления → Проверить*) увидит выход новой версии, покажет список изменений и откроет прямое скачивание нового `.apk`.
- После скачивания пользователю достаточно нажать **«Обновить»** — все города, избранное и настройки уведомлений сохранятся.

---

### Если в Android Studio возникает ошибка `debug.keystore not found`
При скачивании проекта в ZIP файлы `debug.keystore` и `debug.keystore.base64` не попадают в архив (но для выкладки кода на GitHub и сборки через GitHub Actions локальный debug-ключ и не нужен).

Если вы всё же хотите собирать Debug-сборку локально в Android Studio, создайте `debug.keystore` в корне проекта (рядом с `build.gradle.kts`) одной командой в **Terminal**:

**Windows (PowerShell в Android Studio):**
```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```
*(Если `keytool` уже есть в `PATH`, можно просто `keytool -genkeypair ...`, или скопировать системный ключ: `Copy-Item "$env:USERPROFILE\.android\debug.keystore" ".\debug.keystore"`.)*

**macOS / Linux:**
```bash
keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

