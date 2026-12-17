# BlockIQ trên Windows

Ứng dụng hỗ trợ xếp khối 8 × 8 chạy cục bộ trên Windows. Mở **BlockIQ.cmd** để khởi động và mở trình duyệt tại http://localhost:5023. Giữ cửa sổ dòng lệnh mở khi dùng, nhấn Ctrl+C để dừng.

## Thao tác

1. Chọn **Đặt lại bàn** để nhập tay. Nhấn hoặc kéo chuột để tô và xóa. Nhấn từng khối chờ để chọn hình hoặc vẽ trong khung 5 × 5. Kéo khối lên bàn để đặt thử.
2. Với ảnh chụp, kéo thả, chọn tệp hoặc dùng Ctrl+V. Chọn ảnh dọc, rõ nét, toàn bộ lưới nằm giữa và ba khối ở hàng bên dưới. Kiểm tra lại các ô và khối viền cam. Ảnh đủ rõ sẽ tự phân tích, bỏ qua vị trí khay trống. Khi không nhận diện được, hãy chụp lại. Đối chiếu cả điểm và combo vì trường OCR trống sẽ về 0.
3. Nhập số lần liên tiếp chưa xóa, chọn chiến thuật và độ sâu. **Tùy chỉnh** mở 11 trọng số. Biểu tượng bánh răng đổi luật điểm, ngưỡng mất combo và thời gian tối đa.
4. Nhấn **Tìm nước đi** để xem một gợi ý. Cột A–H, hàng 1–8 xác định góc trên trái của khung khối. Chọn từng bước hoặc **Phát** để xem trước. Xác nhận nước đã đặt để theo tiếp các bước còn lại.
5. Sau khối cuối, trang tự trở về khay chọn với ba hình khác nhau. Ưu tiên hình có chỗ đặt trên bàn hiện tại rồi xếp theo số lần bạn đã đặt hình tự chọn hoặc đọc rõ từ ảnh trong tab này. Không tính khối mẫu hay gợi ý chưa xác nhận. Không lưu bộ đếm xuống đĩa. Khi thiếu dữ liệu, dùng [mẫu quan sát iPhone](https://medium.com/@iamsupcat/block-blast-iphone-app-review-same-bot-120k-vs-1-15m-f4f57f8a535c) làm gợi ý ban đầu cho vuông 3 × 3 và thanh 5 ô, chia đều hai hướng thanh. Hình đồng hạng theo thứ tự thư viện. Đây là ước tính, hãy sửa theo khối thực tế.
6. **Mô phỏng** hỗ trợ tự chơi, chơi tay và so sánh nhiều ván. Mỗi chiến thuật nhận cùng chuỗi bộ ba với cùng seed. Mỗi ván tiếp theo tăng seed lên 1. Thống kê chỉ giữ số tổng hợp trong bộ nhớ đến khi máy chủ dừng. Kết quả chạy lô chỉ hiện trong cửa sổ so sánh.

## Cài lại và phát triển

Cần .NET SDK 10 và Python 3.13 x64 có lệnh py. Từ thư mục dự án, chạy trong PowerShell.

~~~powershell
dotnet build -c Release
.\setup-vision.cmd
dotnet run -c Release --no-build
~~~

Lần tải thư viện cần mạng. Sau khi cài xong, không cần API bên ngoài. Nếu thay mã C#, biên dịch lại trước khi dùng BlockIQ.cmd. Có thể mở BlockIQ.csproj trong Visual Studio hoặc mở cả thư mục trong VS Code.

~~~powershell
dotnet bin/Release/net10.0/BlockIQ.dll --test
.\.venv\Scripts\python.exe vision/check.py
~~~

Kiểm thử C# gồm luật, khối trùng, thứ tự bắt buộc, phương án không đầy đủ, đánh đổi điểm với độ linh hoạt, kiểm tra phát lại, đo ba độ sâu và 3.000 phép so sánh với ma trận. Kiểm thử Python dựng ảnh ở ba độ phân giải, kiểm tra OCR và đánh dấu khối thiếu. Chưa có bộ ảnh thật để đo độ chính xác.

## Cấu trúc và giả định

- Core/Game.cs chứa luật và bitboard ulong. Bit 0 là ô trên trái. Xóa hàng và cột đồng thời. Điểm mặc định bằng số ô vừa đặt cộng 10 × số dòng² × combo sau xóa, cộng 100 nếu dọn sạch. Sau ba lần không xóa, combo về 0. Đây là mô hình tùy chỉnh.
- Core/Search.cs duyệt DFS mọi thứ tự và vị trí hợp lệ trong giới hạn thời gian, bỏ hoán vị khối trùng, lưu trạng thái và đặc trưng bàn. Ưu tiên số khối đặt được, giữ liên tục combo ban đầu, sau đó tối đa điểm và dùng combo cuối để phân hạng khi bằng điểm. Nếu bắt đầu từ 0, ưu tiên tạo combo. Nếu không giữ được chuỗi, trả phương án điểm cao nhất trong nhóm đặt nhiều khối nhất. Chỉ hiển thị một kết quả. Fitness và dự đoán tương lai phân hạng các ứng viên đồng hạng. Chế độ chạy lô vẫn so sánh các trọng số độc lập. Khi hết giờ, trả kết quả tìm thấy và bỏ xếp hạng tương lai chưa hoàn chỉnh.
- Nhanh chỉ đánh giá lượt hiện tại. Thông minh chạy 10 kịch bản một lượt, chuyên sâu chạy 32 kịch bản ba lượt, beam rộng 4. Khi đồng hạng, phân định dựa trên 65% Fitness hiện tại, 20% giá trị mô phỏng và tối đa 15 điểm sống sót. Tần suất sinh khối giả định đồng đều. Độ linh hoạt kết hợp tỷ lệ hình đặt được và tỷ lệ vị trí khả dụng. Rủi ro dùng độ linh hoạt hoặc tỷ lệ sống sót mô phỏng, dưới 40% là cao và trên 72% là thấp. Các chỉ số này chưa được hiệu chỉnh với trò chơi thực.
- Simulation.cs chạy song song tối đa ba ván, dùng lại bộ giải C#. Program.cs cung cấp ASP.NET Core Minimal API. Storage.cs chỉ cập nhật bộ trọng số đang dùng vào data/blockiq.db. Trình duyệt lưu luật và giới hạn thời gian.
- vision/read.py dùng OpenCV và RapidOCR qua tiến trình Python theo yêu cầu. Không cần dịch vụ FastAPI riêng. Ảnh gửi đến localhost qua HTTP, truyền vào Python qua stdin và không ghi vào SQLite. Thuật toán ưu tiên giao diện ô trống tối, lưới đều. Ảnh bị cắt, đổi màu nền, hiệu ứng, quảng cáo hoặc khối chờ lệch vị trí có thể gây lỗi.
- wwwroot chứa HTML, CSS và JavaScript. Ứng dụng dành cho người dùng cục bộ, không có đăng nhập. Giữ máy chủ trên localhost.

## API

Ví dụ PowerShell khi máy chủ đang chạy.

~~~powershell
$inputData = @{ board = '0' * 64; blocks = @('111/010','10/10/11','11/11'); mode = 'balanced'; depth = 1 }
Invoke-RestMethod -Uri http://localhost:5023/api/solver/analyze -Method Post -ContentType application/json -Body ($inputData | ConvertTo-Json)
~~~

Bàn là chuỗi 64 ký tự 0 hoặc 1 theo hàng. Khối dùng dấu / để ngăn hàng. index của khối bắt đầu từ 0, row và col từ 1. Mọi đường dẫn dưới đây bắt đầu bằng /api/.

| Phương thức | Đường dẫn | Dữ liệu |
|---|---|---|
| POST | board/validate, solver/analyze, solver/preview | Input như ví dụ. Chỉ analyze tăng bộ đếm phiên |
| POST | board/recognize | Dữ liệu nhị phân PNG, JPEG hoặc WebP dưới 10 MB |
| POST | game/place | JSON gồm input và move gồm index, row, col |
| POST | solver/evaluate | JSON gồm input và mảng moves |
| POST | game/simulate, simulation/batch | seed, games, turns, mode, weights, rules |
| GET | game/draw | Tham số seed và turn |
| GET | blocks, strategies, statistics, settings/weights | Không cần nội dung |
| PUT | settings/weights | Mảng 11 số từ 0 đến 100, tổng dương |
