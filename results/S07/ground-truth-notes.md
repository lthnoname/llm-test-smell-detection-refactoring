# S07 — Nhãn sơ bộ

Đơn vị đánh giá là lớp test–smell. Nhãn 1 khi có ít nhất một phương thức test được khai báo trong lớp thỏa tiêu chí. Lớp cơ sở trừu tượng được tính nếu nằm trong tập đầu vào. Chỉ xét các lớp trong tập TestSmellDetector và JNose đã đối chiếu.

Nguồn là mã Java gốc tại commit `476026ae8bc519b197bc70d55f936b3c6449972d`. SHA-256 và số phương thức được lưu trong `ground-truth-manifest.csv`. Bằng chứng theo phương thức và dòng nguồn nằm trong `ground-truth-evidence.csv`.

Nhãn được trợ lý đề xuất từ phân tích cú pháp mã nguồn và rà soát các trường hợp assertion lặp lại. Đây là nhãn sơ bộ cần người đánh giá độc lập kiểm tra trước khi dùng làm ground truth chính thức. Các nhãn không lấy từ kết quả của hai công cụ.

- Assertion Roulette tính từ hai kiểm tra không có thông điệp riêng trong cùng test. Bao gồm JUnit, AssertJ, các bước xác minh MockMvc và REST Assured. Mockito verify không tính.
- Conditional Test Logic tính if, switch, toán tử ba ngôi và vòng lặp trong test. Không mở rộng vào helper.
- Duplicate Assert xét assertion lặp lại cùng điều kiện và trạng thái. Những kiểm tra sau khi đổi trạng thái hoặc trên hai HTTP response khác nhau được loại.
- Magic Number Test xét literal số mẫu, tham số, giới hạn và ID trong test. Bỏ qua 0, 1, chỉ số truy cập, mã HTTP và số đếm phục vụ thao tác mock. Việc coi ID hoặc số đếm nhỏ là smell có thể cần thống nhất thêm với người đánh giá.

Kết quả đối chiếu TestSmellDetector lấy từ `results/tsdetect/S07/validation-copy-20261225-114440-8e8b74/Output_TestSmellDetection_1798173882474.csv`. Kết quả JNose lấy từ `results/jnose/S07/S07-JNose-result-by-class-verified.csv`. Một lớp có reported_count lớn hơn 0 được tính là dự đoán dương. Precision và Recall để trống khi mẫu số bằng 0. F1 dùng 2TP/(2TP+FP+FN) và để trống khi mẫu số bằng 0.

## Lưu ý về assertion lặp

Trong AbstractClinicServiceTests, kiểm tra kích thước trước và sau khi lưu được xem là kiểm tra hai trạng thái khác nhau. Một số kiểm tra content type giống nhau trong các test controller áp dụng cho các HTTP response khác nhau.
