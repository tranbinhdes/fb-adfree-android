# CLAUDE.md — fb-adfree-android

> Cấu hình tự động hoá được khởi tạo bởi plugin **claude-code-setup** (đồng bộ cùng /home, gbrain và kỷ luật ổ D:).

## 1. Tech Stack
- **Stack**: Android / Kotlin / Gradle Kotlin DSL (build.gradle.kts, app/build.gradle.kts)

## 2. Lệnh Kiểm Chứng Chính
- `.\gradlew.bat testDebugUnitTest`
- `.\gradlew.bat assembleDebug`

## 3. Tự Động Hoá Được Khuyến Nghị (claude-code-setup)
- **Skills ưu tiên**: `/home`, `/tdd`, `/live-project-boards`, `/code-review`, `/unslop`
- **MCP Servers khuyến nghị**:
- codegraph
- agent-reach
- gbrain
- **Hooks đang bật (.claude/settings.json)**:
  - PreToolUse (Edit|Write): Tự động chặn chỉnh sửa nhầm tệp nhạy cảm (.env, secrets.json, keystore, *.jks).

## 4. Quy Chuẩn Bắt Buộc Của Dự Án
- Tuyệt đối không đọc/sửa/commit file trong keystore/ hoặc *.jks. Giữ Android SDK & Gradle cache trên D:\AndroidSdk và D:\.gradle.
- **Giao tiếp & UI**: Tiếng Việt tự nhiên (<html lang="vi">), giữ nguyên thuật ngữ kỹ thuật quốc tế.
- **Kỷ luật ổ D:**: Không tạo cache/build/model nặng trên ổ C:.
- **Cổng bàn giao**: Luôn chạy build/test thực tế, dọn code thừa (/unslop), cập nhật bảng /archify + /graphify (nếu có) và lưu bài học mới vào gbrain.
