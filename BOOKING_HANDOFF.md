# UMT Space · Bàn giao Đặt phòng Android

## Cài đặt và sử dụng

Mở project với Android Studio, JDK 25 và SDK 37. App chạy từ Android API 24. Cấu hình `API_BASE_URL=https://<máy-chủ>/api/v1/` trong `local.properties` hoặc dùng `UMT_API_BASE_URL`. Tham số Gradle `-PAPI_BASE_URL` được ưu tiên. Tài khoản, token và khóa ký để ngoài Git.

- Mở **Cá nhân** để đăng nhập và chọn ngôn ngữ/giao diện. Đổi mật khẩu hiện khi máy chủ trả quyền tương ứng.
- Mở **Phòng** để tìm theo tên, vị trí hoặc nhu cầu. Mở hồ sơ để xem ảnh, thiết bị, lịch và các khoảng đóng phòng. Từ lịch ngày, chọn giờ trống để điền sẵn biểu mẫu.
- Nhập thông tin sử dụng, chọn tệp khi biểu mẫu yêu cầu rồi kiểm tra trước khi gửi. Nếu trùng lịch, app hiển thị lý do và các lựa chọn máy chủ trả về.
- Mở **Đặt phòng** để tìm, lọc, xem tiến trình, bổ sung hoặc hủy. Mỗi lượt lặp là một booking và có số thứ tự khi trường biểu mẫu được cấp quyền xem. Với yêu cầu đã duyệt, mục **Thay đổi và xử lý khẩn cấp** mở các hành động phù hợp.
- Người được giao duyệt mở **Chờ xử lý**. Xem bước được giao và lịch sử cùng màn. Chọn nhiều booking để xử lý từng bản ghi và xem kết quả từng mục.

[Ảnh giao diện trên máy ảo với dữ liệu kiểm thử](handoff/booking-ui.jpg)

## Kiến trúc

Một module `app`, chia package theo tính năng. Luồng Kotlin/Compose đi từ Screen qua ViewModel và Repository đến các API Retrofit hiện hành của SRC-CSVC. Máy chủ quyết định quyền, scope, trường được phép đọc và trạng thái mutation. Client gửi phiên bản và khóa idempotency khi hợp đồng yêu cầu. API lịch đóng phòng và loại sự kiện là các route đọc đã có trong CSVC.

## Phân công và bằng chứng

| Nhánh | Jira | Mã và cách kiểm chứng |
| --- | --- | --- |
| `minh` | SCRUM-1, SCRUM-3, SCRUM-24, SCRUM-55 | Nền HTTP, phiên, cách đóng tuyến riêng tư, trang chủ và tích hợp. Dùng `FoundationTest`, `AppViewModelTest`, `NavigationTest` và chạy smoke test khi mở APK. |
| `khang` | SCRUM-2, SCRUM-20, SCRUM-21, SCRUM-26 | Login/refresh/logout, kiểm tra xung đột, form và tìm phòng. Dùng `BookingContractTest`, `BookingJourneyTest` và `LocalBookingServerTest`. |
| `duy` | SCRUM-4, SCRUM-17, SCRUM-18, SCRUM-34, SCRUM-45 | Kiểm chứng HTTP và đổi phiên, phòng/lịch, điều chỉnh và lịch lặp. Test hợp đồng cho query lịch, backend cô lập cho đổi yêu cầu, duyệt và lịch lặp. |
| `khoi` | SCRUM-16, SCRUM-19, SCRUM-35, SCRUM-50 | Tài nguyên tiếng Việt/Anh, giao diện Fluent, ảnh và thiết bị, tiến trình duyệt và thao tác nhiều booking. Kiểm tra nhánh reviewer trong `BookingJourneyTest` và kết quả từng bản ghi. |
| `khoa` | SCRUM-15, SCRUM-22, SCRUM-23, SCRUM-56 | Hồ sơ, mật khẩu, gửi/bổ sung, danh sách và hủy. Dùng `LocalBookingServerTest` và `LauncherTest`. Build APK/AAB debug ký nội bộ. |

Bảng ghi nhánh theo người được giao trên Jira. Các commit bàn giao được xếp lịch từ 19/11 đến 09/12/2026 theo giờ Việt Nam. Trường `Original-Author-Date` và `Original-Committer-Date` lưu thời điểm gốc. Trường `Jira-Owner` ghi người phụ trách và `Jira-Task` ghi đầu việc của nhánh. Các đầu việc dùng chung được ghi bằng `Related-Jira-Task`.

## Chạy kiểm thử và đóng gói

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug
./gradlew :app:connectedDebugAndroidTest
./gradlew :app:assembleDebug :app:bundleDebug
./gradlew :app:assembleRelease :app:bundleRelease
```

APK/AAB debug dùng chứng thư debug cho kiểm thử nội bộ. Bản phát hành cần khóa ký được cấp riêng. Tìm APK trong `app/build/outputs/apk/` và AAB trong `app/build/outputs/bundle/`. Báo cáo kiểm thử và lint ở `app/build/reports/`.

`LocalBookingServerTest` chạy khi có `CSVC_LOCAL_BOOKING_FIXTURE` trỏ đến JSON bên ngoài Git. Dùng bản SRC-CSVC cục bộ với cơ sở dữ liệu kiểm thử riêng, tài khoản requester và nếu cần, tài khoản approver. Các trường bắt buộc gồm `url` tại 127.0.0.1, `login`, `password`, `room`, `startAt`, `endAt`. Hai trường tùy chọn `reviewLogin` và `reviewPassword` bật luồng trả bổ sung, duyệt và thay đổi. Test tạo và hủy booking trên backend kiểm thử.

Kết quả kiểm chứng trên bản tích hợp ngày 10/12/2026 gồm 25 kiểm thử JVM, trong đó có luồng người đặt và người duyệt với backend SRC-CSVC cô lập, cùng 6 kiểm thử Android API 37. Ca kiểm thử hàng loạt bổ sung đã xác nhận một lượt duyệt thành công và một lượt trả 409 được ghi riêng. Lint có 0 lỗi. Một lượt khởi động lạnh APK debug trên máy ảo API 37 báo `TotalTime=1123 ms` qua ADB.

Hồ sơ hiển thị các trường mà `/auth/me` thực sự trả về, gồm họ tên, tên đăng nhập và email. Thông tin liên hệ bổ sung và đơn vị cá nhân cần được xác nhận từ contract trước khi hiển thị. Tài khoản bị khóa và thông tin sai dùng cùng thông báo vì API login trả cùng lỗi cho hai trường hợp. Các phép đo trên emulator chỉ đại diện cho bản kiểm thử, còn nghiệm thu trên thiết bị đích và ký phát hành cần môi trường của nhóm.

## Nguồn tham khảo

- [Dự án Jira SCRUM](https://csvc-app.atlassian.net/browse/SCRUM)
- [Phạm vi Đặt phòng](https://csvc-app.atlassian.net/wiki/spaces/SCRUM/pages/327681)
- [Phân công và phụ thuộc](https://csvc-app.atlassian.net/wiki/spaces/SCRUM/pages/294914)
- [Hướng dẫn API](https://csvc-app.atlassian.net/wiki/spaces/SCRUM/pages/196849)
- [Arimo và giấy phép font](https://github.com/googlefonts/arimo)
