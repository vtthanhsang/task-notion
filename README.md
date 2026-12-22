# Task Notion

App Android nhỏ có một widget ngoài màn hình chính. Widget hiện các việc chưa xong trong bảng **Schedule** trên Notion (Status chưa tick, Type = Task, xếp theo End Date). Chạm dấu tick là việc được đánh xong trên Notion ngay, chỉ một lần chạm.

## Kết nối Notion (làm một lần)

1. Vào https://www.notion.so/profile/integrations, tạo một integration loại **Internal**, rồi chép mã **Internal Integration Secret**.
2. Mở trang có bảng Schedule trong Notion, bấm **•••** → **Connections**, rồi chọn integration vừa tạo.
3. Mở app **Task Notion** trên điện thoại, dán mã vào ô "Mã kết nối Notion", rồi bấm **Lưu và tải việc**.
4. Bấm **Thêm widget ra màn hình chính**. Cách khác: giữ màn hình chính → Widget → Task Notion.

Mã kết nối chỉ lưu trong bộ nhớ riêng của app trên điện thoại.

## Widget

- Đầu widget ghi ngày hôm nay và số việc hôm nay chưa xong.
- Việc hôm nay đứng ngay dưới ngày. Việc trễ, ngày mai, các ngày sau và việc chưa hẹn ngày nằm trong nhóm có tiêu đề riêng. Việc có giờ hiện giờ ở cuối dòng, việc trễ hiện ngày hết hạn.
- Nút **+** trên widget mở bảng "Thêm việc" ngay trên màn hình chính: gõ tên, chọn Hôm nay / Ngày mai / ngày khác, thêm giờ nếu cần. Việc mới được tạo trong bảng Schedule (Type = Task) và hiện ngay trên widget.
- Nút **Task ▾** trên widget mở menu nhỏ ngay bên dưới: **Chỉ Task** (chỉ việc có Type = Task) hoặc **Tất cả** (cả Habit; việc Habit có dấu lặp lại ↻). App nhớ lựa chọn này.
- Chạm vào tên việc để mở việc đó trong Notion.
- Chạm ô vuông đầu dòng: việc biến mất ngay và được tick Status trên Notion. Nếu Notion báo lỗi, việc hiện lại kèm lý do.
- Danh sách nằm trong một thẻ riêng, có đường kẻ mảnh giữa các việc; nhóm "Trễ hạn" có tiêu đề màu đỏ.
- Widget hiện tối đa 30 việc; dòng cuối "Còn … việc nữa · mở Notion" mở bảng Schedule.
- Đổi màu trong app: 6 bộ màu (Xanh trời, Xanh lá, Hồng, Tím, Be, Xám), mỗi bộ có bản sáng và tối theo máy.
- Widget tự làm mới khoảng 30 phút một lần, hoặc khi bấm nút làm mới.

## Build lại

Cần JDK 17 trở lên và Android SDK (platform 35, build-tools 35).

```
./gradlew assembleRelease
```

File APK nằm ở `app/build/outputs/apk/release/app-release.apk`. App được ký bằng khoá `app/debug.keystore` có sẵn trong project (khoá debug tiêu chuẩn của Android), nên các bản build sau cài đè lên bản cũ được mà không phải gỡ app.

## Các file chính

- `TaskWidget.kt`: giao diện widget (Jetpack Glance), nút tick, nút làm mới
- `NotionApi.kt`: hai lệnh gọi Notion API (lấy việc, tick xong)
- `Sync.kt`: tải việc theo lịch bằng WorkManager
- `TaskStore.kt`: lưu cài đặt và danh sách việc trên máy
- `MainActivity.kt`: màn hình nhập mã kết nối
