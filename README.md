# VietFlipKey

Bàn phím tiếng Việt (Telex/VNI) cho **màn hình ngoài Xiaomi Mix Flip / Mix Flip 2**.
Không cần root, không gỡ hay thay bàn phím Sogou.

## Cách hoạt động
- Một **dịch vụ trợ năng** theo dõi ô nhập chữ đang được chọn.
- Khi ô nhập nằm ở màn hình ngoài, app hiện **nút nổi "Vi"** và ẩn bàn phím Sogou.
- Bấm "Vi" sẽ mở **bàn phím do app tự vẽ**. Chữ gõ ra được **điền thẳng vào ô nhập**.
- Nếu app nào không cho điền trực tiếp, bấm **Xong** để chép chữ, rồi nhấn giữ ô nhập và chọn **Dán**.
- App **không có quyền Internet**, nên không gửi dữ liệu đi đâu.

## Build bằng Android Studio (trên Mac)
1. Cài **Android Studio** (bản mới nhất) từ developer.android.com/studio.
2. Giải nén thư mục `VietFlipKey`, mở Android Studio, chọn **Open** rồi chọn thư mục đó.
3. Chờ **Gradle Sync** chạy xong (lần đầu sẽ tải Gradle và Android SDK, mất vài phút).
   - Nếu Android Studio đề nghị nâng cấp phiên bản AGP hoặc Gradle thì đồng ý.
4. Chọn **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
5. File APK nằm ở `app/build/outputs/apk/debug/app-debug.apk`.

## Cài lên điện thoại
Trong 开发者选项, bật **USB安装** (USB install), rồi chạy:
```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Bật dịch vụ trợ năng
Vì app không cài từ cửa hàng, Android sẽ chặn quyền trợ năng ("cài đặt bị hạn chế"). Cho phép bằng lệnh:
```
adb shell appops set vn.vietflipkey ACCESS_RESTRICTED_SETTINGS allow
```
Sau đó mở app **VietFlipKey**, bấm **Mở Cài đặt Trợ năng**, tìm **VietFlipKey** và bật lên.

Hoặc bật thẳng bằng ADB. Cách này cần bật USB调试（安全设置）:
```
adb shell settings put secure enabled_accessibility_services vn.vietflipkey/vn.vietflipkey.VietKeyService
adb shell settings put secure accessibility_enabled 1
```

Nên cho app chạy nền không giới hạn (**Tiết kiệm pin → Không hạn chế**) để HyperOS không tắt dịch vụ.

## Dùng thử
Gập máy, mở Zalo hoặc Tin nhắn ở màn hình ngoài (qua MixFlipTool), chạm vào ô nhập, rồi bấm nút **Vi**.
- **Telex/VNI**: bấm nút ở góc trên để đổi kiểu gõ.
- **VI/EN**: bật hoặc tắt bỏ dấu (khi gõ tiếng Anh).
- **⇧** để viết hoa; bấm nhanh 2 lần để khoá chữ hoa.
- Giữ **⌫** để xoá liên tục.
- Nút Vi có thể kéo đi chỗ khác.

## Xem log khi có lỗi
```
adb logcat -s VietFlipKey
```
