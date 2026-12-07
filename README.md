<p align="center">
  <img src="docs/screenshots/banner.svg" alt="FB AdFree Android Banner" width="100%" />
</p>

<p align="center">
  <strong>🌐 Ngôn ngữ / Language:</strong>
  &nbsp;🇻🇳 <strong>Tiếng Việt</strong>
  &nbsp;|&nbsp;
  <a href="README.en.md">🇺🇸 English</a>
</p>

<p align="center">
  <a href="https://github.com/tranbinhdes/fb-adfree-android/releases/latest">
    <img src="https://img.shields.io/badge/Phiên%20bản-v4.3.1-1877F2?style=for-the-badge&logo=android&logoColor=white" alt="Version v4.3.1" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Dung%20lượng-~2.16%20MB-0A58CA?style=for-the-badge" alt="APK Size 2.16 MB" />
  <img src="https://img.shields.io/badge/Đa%20ngôn%20ngữ-6%20Ngôn%20ngữ-8E44AD?style=for-the-badge" alt="Multi-Language" />
  <img src="https://img.shields.io/badge/Giấy%20phép-100%25%20Miễn%20phí%20trọn%20đời-2ECC71?style=for-the-badge" alt="100% Free Forever" />
  <img src="https://img.shields.io/badge/Cập%20nhật-Tự%20động%20qua%20GitHub-24292F?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Auto Update" />
</p>

<p align="center">
  <a href="https://github.com/tranbinhdes/fb-adfree-android/releases/latest">
    <strong>⬇️ TẢI XUỐNG FILE APK MỚI NHẤT (MIỄN PHÍ 100%)</strong>
  </a>
  &nbsp;&middot;&nbsp;
  <a href="#-có-gì-mới-changelog">Có gì mới</a>
  &nbsp;&middot;&nbsp;
  <a href="#-giới-thiệu-chi-tiết-about">Giới thiệu</a>
  &nbsp;&middot;&nbsp;
  <a href="#-hình-ảnh-minh-họa-giao-diện">Hình ảnh</a>
  &nbsp;&middot;&nbsp;
  <a href="#-toàn-bộ-tính-năng-phần-mềm">Tính năng</a>
  &nbsp;&middot;&nbsp;
  <a href="#-đăng-ký--sử-dụng-miễn-phí-trọn-đời">Miễn phí trọn đời</a>
  &nbsp;&middot;&nbsp;
  <a href="#-tuyên-bố-từ-chối-trách-nhiệm-disclaimer">Từ chối trách nhiệm</a>
</p>

---

## 🆕 Có gì mới (Changelog)

### `v4.3.1` — Mới nhất (Siêu nhẹ ~2.17 MB)
- **Sửa triệt để lỗi thanh Facebook & tab Reels chồng đè lên thanh trạng thái (đồng hồ, Wi-Fi, pin)**: Chuyển `MainActivity` về `ComponentActivity` sạch (không còn bị `AppCompatActivity` SubDecor nuốt mất `statusBars` insets), đồng thời áp dụng `WindowInsets.systemBars.union(WindowInsets.displayCutout)` và tự động làm mới insets khi quay lại app.

### `v4.3.0`
- **Sửa triệt để lỗi mở video Reels bị khựng ban đầu**: Bỏ swap lại `video.src` giữa chừng và bỏ `getBoundingClientRect()` đồng bộ trên Reels; tự động tạm dừng quét bài viết Feed khi đang xem Reels để khung hình đầu tiên phát mượt tức thì.
- **Sửa lỗi Reels cuộn xuống bị trùng lặp & nhảy về video đầu tiên**: Bảo toàn 100% chiều cao các slide cho Bloks virtualizer và chặn ghi đè nguồn video từ URL cũ khi cuộn nhanh.
- **Tối ưu dung lượng & loại bỏ tính năng thừa**: Gỡ bỏ dịch AI & phụ đề AI, giảm dung lượng APK về lại siêu nhẹ **~2.17 MB**.

### `v4.1.0`
- **Hỗ trợ 6 ngôn ngữ giao diện**: Tự động theo máy, Tiếng Việt, English, 日本語, 한국어, 中文 — đổi tức thì 1 chạm trong Cài đặt.
- **Trang giới thiệu GitHub mới**: Thay toàn bộ bằng hình minh họa sạch không chứa thông tin cá nhân, bổ sung tài liệu song ngữ Việt / Anh.

### `v4.0.0`
- **Tự động cập nhật qua GitHub Releases**: Tự kiểm tra bản mới định kỳ (6 giờ/lần) + nút *Kiểm tra cập nhật (GitHub)*, tải APK có thanh tiến trình `%` và cài đặt 1 chạm ngay trong app.
- **Giao diện đồng nhất 100% Sáng / Tối theo Facebook**: Loại bỏ AMOLED và nút đổi theme thừa; toàn bộ menu, hộp thoại Native và thanh trạng thái tự động khớp màu Facebook.

### `v3.6.0` – `v3.8.5`
- **Tắt màn hình (nghe tiếng)** cho Reels/Video dài (giữ mạng ổn định trên Android 11–15, chạm đúp mở lại, tự tắt lặp lại với video > 15 phút).
- **Lịch sử 120 bài viết & Reels đã xem** kèm ảnh thu nhỏ, **Thông báo hệ thống trên điện thoại**, **Sửa đơ Bình luận & khôi phục bộ lọc bình luận**.
- **Bộ tiện ích Facebook Plus**: Xem Story ẩn danh, chặn *Đã xem* & *Đang nhập...* Messenger, chống bấm nhầm Thích/Kết bạn, tắt tự động phát Video, ẩn khay Stories, chỉnh cỡ chữ `90%–120%`.

---

## 📖 Giới thiệu chi tiết (About)

**FB AdFree** là ứng dụng trình duyệt Facebook chuyên biệt cho **Android (8.0 trở lên)** được phát triển bởi **Trần Bình (FB: Hira Takahashi)** nhằm mang lại trải nghiệm lướt Facebook **sạch quảng cáo, hỗ trợ đa ngôn ngữ, siêu nhẹ và tôn trọng tuyệt đối quyền riêng tư**.

### Điểm nổi bật cốt lõi
- **Siêu gọn nhẹ (~2.16 MB)**: Tối ưu biên dịch bằng R8 Code & Resource Shrinking, tiêu thụ cực ít RAM và pin.
- **100% cục bộ & an toàn tuyệt đối**: Mọi thuật toán chặn quảng cáo, lọc bài viết gợi ý, lưu lịch sử đã xem và quản lý đa tài khoản đều xử lý **trực tiếp trên thiết bị**. Cookie đăng nhập được mã hóa chuẩn **AES-256-GCM**, **không máy chủ trung gian, không thu thập dữ liệu**.
- **Hỗ trợ đa ngôn ngữ giao diện**: Giao diện ứng dụng hỗ trợ **6 chế độ ngôn ngữ** (*Tự động theo máy · Tiếng Việt · English · 日本語 · 한국어 · 中文*), đổi tức thì 1 chạm không cần khởi động lại app.
- **Giao diện đồng nhất 100% theo Facebook**: Menu công cụ, toàn bộ hộp thoại Native và thanh trạng thái tự động đồng bộ Sáng (`#FFFFFF`) hoặc Tối (`#242526`) khớp hoàn toàn với Facebook.
- **Tự động cập nhật qua GitHub Releases**: Cài đặt 1 lần duy nhất — mọi phiên bản mới sẽ tự thông báo, tải APK có thanh tiến trình và cài đặt 1 chạm ngay trong ứng dụng.

---

## 🖼️ Hình ảnh minh họa giao diện

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/preview-feed.svg" alt="Bảng tin sạch quảng cáo & Dịch tự động" width="240" />
      <br />
      <sub><strong>Bảng tin sạch &amp; Dịch tự động</strong><br />Chặn quảng cáo + dịch bài viết ngoại ngữ ngay trong luồng đọc</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/preview-menu.svg" alt="Menu công cụ nhanh đồng nhất giao diện Facebook" width="240" />
      <br />
      <sub><strong>Menu công cụ nhanh</strong><br />Đồng nhất 100% Sáng/Tối theo Facebook, thao tác 1 chạm</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/preview-updater.svg" alt="Tự động cập nhật GitHub & Đa ngôn ngữ" width="240" />
      <br />
      <sub><strong>Đa ngôn ngữ &amp; Tự cập nhật GitHub</strong><br />Chuyển 6 ngôn ngữ tức thì &amp; cập nhật APK trực tiếp từ GitHub</sub>
    </td>
  </tr>
</table>

---

## ✨ Toàn bộ tính năng phần mềm

### 1. 🌐 Hỗ trợ Đa ngôn ngữ giao diện (6 chế độ)
- **6 lựa chọn ngôn ngữ giao diện**: **Tự động theo máy**, **Tiếng Việt**, **English**, **日本語 (Nhật)**, **한국어 (Hàn)** và **中文 (Trung)** — chuyển đổi ngay lập tức không cần khởi động lại app.

### 2. 🛡️ Lá chắn AI chặn quảng cáo & dọn sạch Bảng tin
- **Chặn bài viết *Được tài trợ (Sponsored)*** đa ngôn ngữ ngay trên thiết bị.
- **Tự động phát hiện & bỏ qua quảng cáo Reels** không làm gián đoạn trải nghiệm xem.
- **Tùy chọn dọn sạch Bảng tin**: Ẩn *"Gợi ý cho bạn"*, ẩn *"Những người bạn có thể biết"*, ẩn khay Reels ngắn và ẩn khay Tin (Stories).
- **Bộ đếm thời gian thực** hiển thị số quảng cáo & trình theo dõi đã chặn.

### 3. 🎨 Giao diện đồng nhất Facebook & Tùy biến UX
- **Đồng nhất 100% Sáng / Tối theo Facebook** trên thanh trạng thái và toàn bộ hộp thoại Native.
- **Ghim cố định thanh công cụ gốc của Facebook** ở đỉnh màn hình khi cuộn.
- **Chỉnh cỡ chữ (`90% · 100% · 110% · 120%`)** và **Chế độ Giao diện Máy tính (`www.facebook.com`)**.
- **Nút công cụ nổi cạnh bên**: Mỏng gọn, kéo thả tự do lên/xuống và tự ghi nhớ vị trí.

### 4. 🌙 Tắt màn hình (nghe tiếng) & Tối ưu Video / Reels HD
- **Nút riêng *"Tắt màn hình (nghe tiếng)"***: Đưa màn hình về đen tuyền để nghe podcast/nhạc/Reels nền; tích hợp dịch vụ `mediaPlayback` (`PARTIAL_WAKE_LOCK` + `WifiLock`) giữ mạng ổn định trên Android 11–15. **Chạm đúp** để mở lại.
- **Nút nguồn vật lý an toàn**: Tắt máy ở chế độ bình thường sẽ tự động tạm dừng mọi video/âm thanh ngay lập tức.
- **Tự tắt lặp lại với video dài (`> 15 phút`)**, mở khóa luồng **HD 720p/1080p** trên Wi-Fi & 4G/5G và tùy chọn **Tắt tự động phát Video trên Bảng tin**.

### 5. ⬇️ Tải Video / Ảnh HD & 🕘 Lịch sử bài viết, Reels đã xem
- **Tải Video / Reels HD & Ảnh 1 chạm** lưu thẳng về thư viện máy qua Android `DownloadManager`.
- **Lịch sử 120 bài viết & Reels đã xem** kèm ảnh thu nhỏ và bộ lọc *Tất cả / Reels / Bài viết*.

### 6. 🔐 Quản lý đa tài khoản & Quyền riêng tư (Facebook Plus)
- **Đa tài khoản 1 chạm** (mã hóa AES-256-GCM cục bộ), hỗ trợ đăng nhập trực tiếp hoặc nhập Cookie (`c_user` / `xs`).
- **Mở Messenger ngay trong app** không cần cài thêm ứng dụng Messenger.
- **Xem Story ẩn danh (Stealth Story)** & **Chặn *"Đã xem"* / *"Đang nhập..."* Messenger**.
- **Chống bấm nhầm Thích / Kết bạn** bằng hộp xác nhận nhanh, **Sao chép nhanh văn bản & bình luận**, và **Thông báo đẩy lên điện thoại**.

### 7. 🔄 Tự động cập nhật qua GitHub Releases
- Tự động kiểm tra bản mới định kỳ mỗi **6 giờ** + nút **Kiểm tra cập nhật (GitHub)** trong menu.
- Tải trực tiếp APK từ GitHub Releases kèm thanh tiến trình `%` và mở trình cài đặt hệ thống 1 chạm.

---

## 🎁 Đăng ký & Sử dụng miễn phí trọn đời

> **FB AdFree hoàn toàn MIỄN PHÍ 100% và miễn phí mãi mãi cho mọi người dùng.**

- ✅ **Không cần đăng ký tài khoản ứng dụng**, không key kích hoạt, không thu phí.
- ✅ **Không có gói VIP / Pro**, mở khóa sẵn 100% mọi tính năng.
- ✅ **Không chèn quảng cáo của bên thứ ba**, không bán dữ liệu người dùng.

### Cài đặt nhanh trong 3 bước
1. Tải file **`Facebook-AdFree-v4.3.1.apk`** tại [**GitHub Releases**](https://github.com/tranbinhdes/fb-adfree-android/releases/latest).
2. Mở file `.apk` vừa tải trên Android (chọn *Cho phép cài đặt ứng dụng không rõ nguồn gốc* nếu máy hỏi).
3. Mở **FB AdFree** và đăng nhập Facebook của bạn — các phiên bản tiếp theo sẽ tự cập nhật qua GitHub.

---

## ⚠️ Tuyên bố từ chối trách nhiệm (Disclaimer)

1. **Dự án độc lập**: **FB AdFree** là dự án cá nhân độc lập, **không liên kết, không đại diện, không được tài trợ hay chứng thực** bởi **Meta Platforms, Inc.** hoặc **Facebook**.
2. **Quyền sở hữu trí tuệ**: Mọi tên thương hiệu, biểu trưng, nội dung và dịch vụ của Facebook thuộc quyền sở hữu hợp pháp của **Meta Platforms, Inc.** và các chủ sở hữu tương ứng.
3. **Bảo mật & Dữ liệu cục bộ**: Toàn bộ phiên đăng nhập, cookie, tùy chọn và lịch sử đã xem chỉ lưu cục bộ và mã hóa trên thiết bị của người dùng. Tác giả không vận hành máy chủ lưu tài khoản và không thu thập bất kỳ dữ liệu cá nhân nào.
4. **Trách nhiệm sử dụng**: Phần mềm được cung cấp theo nguyên trạng (*"AS IS"*) hoàn toàn miễn phí. Người dùng tự chịu trách nhiệm tuân thủ Điều khoản dịch vụ của Facebook, bản quyền nội dung và pháp luật hiện hành.

---

## 👨‍💻 Bản quyền & Tác giả

- **Tác giả**: **Trần Bình** (FB: **Hira Takahashi**)
- **Kho mã nguồn & Cập nhật chính thức**: https://github.com/tranbinhdes/fb-adfree-android
- **Báo lỗi & Góp ý**: Mở một [GitHub Issue](https://github.com/tranbinhdes/fb-adfree-android/issues).

*© Bản quyền thuộc về Trần Bình (FB: Hira Takahashi). Miễn phí trọn đời cho cộng đồng.*
