# Voice Assistant (Wake Word “Эй Джарвис” / “Hey Jarvis”)

## Что умеет
- Постоянный Foreground Service с уведомлением: состояния **Always listening / Recognizing / Generating / Speaking**.
- Локальный wake word Porcupine (Jarvis), beep → STT (Android SpeechRecognizer, ru-RU) → локальный LLM (llama.cpp JNI).
- Правила + LLM JSON-команды: открыть приложение/настройки, клик/ввод через Accessibility (только после подтверждения в нотификации).
- Ответы вслух (TextToSpeech ru-RU), история последних реплик хранится локально (DataStore), аудио не сохраняется.

## Требования
- Android SDK (compile/target 34, minSdk 26), JDK 17. SDK путь уже прописан в `local.properties` (`sdk.dir=...`).
- NDK + CMake: в репо лежит локальный CMake 3.22.1 и ninja (`tools/…`, `cmake.dir` задан в `local.properties`).
- Picovoice access key: замените `PICOVOICE_ACCESS_KEY` в `app/build.gradle.kts` (стоит `YOUR_ACCESS_KEY`).
- Модель GGUF не входит в APK. Рекомендуемые: **Qwen2.5-Instruct 3B/7B, Q4_K_M**.

## Сборка
```bash
export JAVA_HOME=/tmp/temurin17    # ваш JDK17
./gradlew assembleDebug
```
Готовый APK: `app/build/outputs/apk/debug/app-debug.apk`

## Настройка на телефоне
1. Установить APK: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
2. В приложении на главном экране нажать **Выбрать .gguf**, указать модель через SAF → она скопируется в `files/models/` и путь сохранится в DataStore.
3. Разрешения (экран Permissions):
   - RECORD_AUDIO
   - POST_NOTIFICATIONS (Android 13+)
   - Ignore battery optimizations (отдельный системный экран)
   - Accessibility service (для действий после подтверждения)
4. Включить переключатель **Always listening** → появится постоянное уведомление, сервис не останавливается при гашении экрана/наушниках.
5. Перезагрузка: если Always listening был включён, сервис стартует из `BOOT_COMPLETED` сразу в foreground.

## Тест сценарий
1) Включить Always listening.  
2) Погасить экран.  
3) Сказать «Эй Джарвис».  
4) После короткого beep произнести команду, напр.:  
   - «открой настройки wifi»  
   - «открой Telegram»  
   - «напиши привет»  
5) Если LLM вернул действия с Accessibility, придёт нотификация с кнопками **Выполнить / Отмена**.  
6) Ответ озвучится в динамик/наушники, запись в истории появится в разделе History.

## Безопасность и ограничения
- Никакого отправления аудио или текста в облако; LLM работает офлайн (llama.cpp JNI).
- Accessibility-операции выполняются только после явного подтверждения пользователя.
- Запрос на исключение из оптимизации батареи обязателен для стабильного wake word.

## Структура
- `app/src/main/java/com/example/voiceassistant/`
  - `ui/` — Compose экраны, модель и выбор модели, Abort.
  - `service/` — ForegroundService, уведомления, wake lock, BOOT_COMPLETED.
  - `wakeword/` — Porcupine wrapper (AudioRecord 16k PCM).
  - `stt/` — SpeechRecognizer ru-RU.
  - `tts/` — TextToSpeech ru-RU + AudioFocus.
  - `llm/` — PromptBuilder с системным промптом, JSON парсер, LocalLlm wrapper.
  - `actions/` — intents + accessibility действия.
  - `accessibility/` — AccessibilityService, клики/ввод.
  - `data/preferences/` — DataStore (always listening, путь к модели).
  - `data/history/` — история последних реплик (10) в DataStore.
- `llm_native/` — Android library с CMake, JNI `libllama.so`, встроенный исходник llama.cpp.
- `tools/` — локальный cmake и ninja (используются gradle по `cmake.dir`).

## Примечания
- Системный промпт зашит в `PromptBuilder.SYSTEM_PROMPT` (русский, правила JSON).
- Stop‑sequence для генерации: `["\\n\\nПользователь:","\\n\\nUser:","\\n\\nAssistant:","\\n\\nАссистент:"]`.
- Если LLM выдаёт невалидный JSON, приложение запрашивает повтор: «Верни только валидный JSON…» и падает обратно на текстовый ответ.
- Abort кнопка в UI/уведомлении вызывает native `abort()` и возвращает в режим Always listening.
"# KarasGPT" 
