# Block Blast Solver · BlockIQ

BlockIQ gợi ý cách đặt tối đa ba khối trên bàn 8 × 8. Bộ giải xét các thứ tự đặt hợp lệ, ưu tiên đặt được nhiều khối, giữ combo rồi tối ưu điểm theo luật mô phỏng. Người chơi tự đặt khối.

| Phiên bản | Phù hợp khi | Công nghệ |
| --- | --- | --- |
| [Android 1.20](#android) | Muốn xem nước đi trong lúc chơi, nhập tay hoặc phân tích ảnh | Java, WebView, MediaProjection, Picture-in-Picture |
| [Web cục bộ](#web) | Muốn thử nhiều chiến thuật, chỉnh luật và so sánh kết quả | ASP.NET Core 10, JavaScript, SQLite, Python |

Đây là công cụ độc lập, không liên kết với nhà phát hành Block Blast. Điểm và combo là ước tính. Gợi ý phụ thuộc vào trạng thái bàn và các khối hiện có.

## Lấy mã nguồn

Dùng tài khoản có quyền truy cập repo. Các lệnh bên dưới chạy trong PowerShell tại thư mục gốc của bản sao.

~~~powershell
git clone https://github.com/AT2711/block-blast-solver.git
cd block-blast-solver
~~~

## Android

Máy chạy Android 10 trở lên. Để tạo APK trên Windows, cài JDK 17, Android SDK Platform 35, Build Tools 36.0.0 và Platform Tools. Thêm thư mục bin của JDK và platform-tools vào PATH để PowerShell tìm được keytool.exe và adb.exe.

~~~powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\android\build.ps1
~~~

Chép **android/BlockIQ.apk** sang điện thoại và mở để cài. Lần biên dịch đầu tạo khóa thử nghiệm **android/local.p12**. Khóa mặc định chỉ dùng để phát triển. Để cập nhật bản đang cài, cần dùng đúng khóa đã ký bản đó. Repo không chứa khóa gốc hay APK.

### Sử dụng

1. Mở trò chơi theo chiều dọc, sau đó vào **BlockIQ → Trực tiếp**. Cho phép thông báo để truy cập nhanh các nút dừng.
2. Chọn **Bắt đầu chia sẻ** để nhận gợi ý hoặc **Quay và gợi ý** để lưu thêm video. Xác nhận phạm vi chia sẻ trong hộp thoại Android.
3. Quay lại trò chơi. Kéo cửa sổ nhỏ lên trên bàn để tránh che lưới hoặc khay. Đối chiếu khối được đánh dấu với các ô màu cam.
4. **Dừng quay** lưu video và tiếp tục nhận diện. **Dừng chia sẻ** kết thúc phiên. Video MP4 không âm thanh, rộng 480 px, lưu trong **Movies/BlockIQ**.

**Thủ công** cho phép sửa bàn, chọn khối và xem lại từng bước. **Từ ảnh** dùng ảnh chụp có đủ bàn và khay. Hai chế độ này không cần chia sẻ màn hình.

### Xử lý sự cố

| Hiện tượng | Cách kiểm tra |
| --- | --- |
| Không thấy cửa sổ nhỏ khi chơi | Kiểm tra quyền Hình trong hình của BlockIQ, quay lại tab Trực tiếp và chọn Mở cửa sổ nhỏ. |
| Video chỉ có trò chơi | Khi chia sẻ riêng trò chơi, Android có thể loại cửa sổ BlockIQ. Chọn toàn màn hình nếu muốn ghi cả gợi ý. Phạm vi này có thể ghi cả thông báo và nội dung riêng tư. |
| Đọc sai khối hoặc chưa có gợi ý | Đưa cửa sổ khỏi vùng chơi, thả khối và chờ hiệu ứng kết thúc. Nếu vẫn sai, dùng chế độ thủ công. |
| APK không cài đè được | Kiểm tra khóa ký và mã phiên bản trước khi cài. |

Ứng dụng Android xử lý hình ảnh trên máy, không yêu cầu quyền Internet hay micro. Dừng chia sẻ trước khi mở dữ liệu riêng tư. Chỉ gửi ảnh hoặc video đã che thông tin cá nhân khi báo lỗi.

## Web

Cài .NET SDK 10 trên Windows. Chạy các lệnh sau để biên dịch và mở [localhost:5023](http://localhost:5023).

~~~powershell
dotnet build -c Release
.\BlockIQ.cmd
~~~

Để đọc ảnh trên web, cài thêm Python 3.13 x64 và chạy **.\setup-vision.cmd** từ thư mục gốc. Cần mạng để tải thư viện ban đầu. Giữ máy chủ trên localhost vì ứng dụng không có đăng nhập. Nhấn Ctrl+C để dừng.

Xem [hướng dẫn web, luật điểm, mô phỏng và API](docs/web.md).

## Kiểm thử

Chạy riêng từng nhóm sau khi chuẩn bị môi trường tương ứng. Kiểm thử Java dùng JDK 17 và không cần máy ảo.

~~~powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\android\test.ps1
dotnet bin/Release/net10.0/BlockIQ.dll --test
.\.venv\Scripts\python.exe vision/check.py
~~~

Các ca thử bao gồm so sánh bàn với ma trận, nhận diện khối trên ảnh dựng, thay nền, xóa sạch bàn, giữ combo và phát lại nước đi. Cần kiểm thử riêng việc cấp quyền, cửa sổ nổi và phát lại MP4 trên thiết bị. Kết quả ảnh dựng không đại diện cho mọi giao diện trò chơi.

## Cấu trúc mã

| Đường dẫn | Vai trò |
| --- | --- |
| [android](android/) | Main và BoardWindow điều khiển giao diện. Reader nhận khung hình, GameVideo ghi MP4. |
| [android/Vision.java](android/Vision.java), [StableBoard](android/StableBoard.java) | Nhận diện bàn, khay và kiểm tra trạng thái ổn định |
| [android/Solver.java](android/Solver.java), [Core](Core/) | Bộ giải Android và bộ giải C# |
| [wwwroot](wwwroot/), [Program.cs](Program.cs) | Giao diện web và API cục bộ |
| [vision](vision/) | Nhận diện ảnh và OCR cho bản web |

## Đóng góp và bản quyền

Khi báo lỗi, ghi phiên bản, thiết bị, chế độ chia sẻ, các bước tái hiện, kết quả mong đợi và kết quả thực tế. Khi sửa thuật toán, bổ sung ca thử tái hiện lỗi trong nhóm tương ứng.

Mã dự án chưa được cấp giấy phép phân phối công khai. Giấy phép phông chữ và biểu tượng đi kèm nằm trong [android/assets](android/assets/) và [wwwroot/art](wwwroot/art/).
