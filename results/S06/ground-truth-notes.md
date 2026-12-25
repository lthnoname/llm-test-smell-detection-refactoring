# S06 — Nhãn sơ bộ

Đơn vị đánh giá là lớp test–smell. Nhãn 1 khi có ít nhất một phương thức test được khai báo trong lớp thỏa tiêu chí. Lớp cơ sở trừu tượng được tính nếu nằm trong tập đầu vào. Chỉ xét các lớp trong tập TestSmellDetector và JNose đã đối chiếu.

Nguồn là mã Java gốc tại commit `3be767b4d6ebde5e331302c546d31a3e6884737c`. SHA-256 và số phương thức được lưu trong `ground-truth-manifest.csv`. Bằng chứng theo phương thức và dòng nguồn nằm trong `ground-truth-evidence.csv`.

Nhãn được trợ lý đề xuất từ phân tích cú pháp mã nguồn và rà soát các trường hợp assertion lặp lại. Đây là nhãn sơ bộ cần người đánh giá độc lập kiểm tra trước khi dùng làm ground truth chính thức. Các nhãn không lấy từ kết quả của hai công cụ.

- Assertion Roulette tính từ hai kiểm tra không có thông điệp riêng trong cùng test. Bao gồm JUnit, AssertJ, các bước xác minh MockMvc và REST Assured. Mockito verify không tính.
- Conditional Test Logic tính if, switch, toán tử ba ngôi và vòng lặp trong test. Không mở rộng vào helper.
- Duplicate Assert xét assertion lặp lại cùng điều kiện và trạng thái. Những kiểm tra sau khi đổi trạng thái hoặc trên hai HTTP response khác nhau được loại.
- Magic Number Test xét literal số mẫu, tham số, giới hạn và ID trong test. Bỏ qua 0, 1, chỉ số truy cập, mã HTTP và số đếm phục vụ thao tác mock. Việc coi ID hoặc số đếm nhỏ là smell có thể cần thống nhất thêm với người đánh giá.

Kết quả đối chiếu TestSmellDetector lấy từ `results/tsdetect/S06/validation-copy-20261225-114323-bfe6be/Output_TestSmellDetection_1798173803941.csv`. Kết quả JNose lấy từ `results/jnose/S06/S06-JNose-result-by-class-verified.csv`. Một lớp có reported_count lớn hơn 0 được tính là dự đoán dương. Precision và Recall để trống khi mẫu số bằng 0. F1 dùng 2TP/(2TP+FP+FN) và để trống khi mẫu số bằng 0.

## Lưu ý về assertion lặp

Trong ClinicServiceTests, các kiểm tra Optional hoặc kích thước danh sách trước và sau khi lưu được xem là kiểm tra các trạng thái khác nhau. Trong CrashControllerIntegrationTests, các kiểm tra khóa và nội dung phản hồi kiểm tra các thuộc tính khác nhau.
