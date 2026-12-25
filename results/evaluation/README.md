# Tổng hợp đánh giá S01–S09

- `summary.csv` chứa TP, FP, FN, TN, Precision, Recall và F1 theo dự án, công cụ, smell. ALL là tổng micro trên 9 dự án.
- `labels.csv` chứa nhãn lớp–smell dùng để tính bảng. Nhãn gốc và nhãn sau rà soát được giữ riêng. S01 được gộp từ nhãn phương thức bằng phép OR.
- `review.csv` chứa các FP/FN còn lại và các đề xuất điều chỉnh nhãn, kèm bằng chứng nguồn khi có. Mỗi dòng bất đồng ứng với một công cụ và một cặp lớp–smell.

Các nhãn sau rà soát vẫn là **sơ bộ**. Trợ lý đối chiếu cú pháp mã nguồn và xem các trường hợp assertion lặp hoặc khác trạng thái. Chưa có người đánh giá độc lập xác nhận. Phân tích cú pháp có thể bỏ sót smell ngữ nghĩa, helper và kiểm tra tùy biến. Với FP không có vị trí báo cáo từ công cụ, bằng chứng là ví dụ giá trị bị loại hoặc ghi chú rà soát lớp.

## Quy ước

- Đánh giá ở mức lớp–smell cho 4 smell. Dự đoán dương khi reported_count > 0.
- Assertion Roulette tính nhiều kiểm tra JUnit, AssertJ, MockMvc hoặc REST Assured thiếu thông điệp riêng trong cùng test. Mockito verify không tính là assertion.
- Conditional Test Logic tính nhánh, vòng lặp và biểu thức ba ngôi trong test.
- Duplicate Assert yêu cầu kiểm tra dư thừa cùng trạng thái. Truy vấn lại sau thay đổi hoặc kiểm tra trên phản hồi khác được xem xét riêng.
- Magic Number Test xét số mẫu, ID và tham số nghiệp vụ viết trực tiếp. Loại 0, 1, chỉ số, mã HTTP và số phục vụ thao tác mock như timeout. Ranh giới ID và số đếm nhỏ cần thống nhất với người đánh giá.
- Precision và Recall để trống khi mẫu số bằng 0. F1 = 2TP/(2TP+FP+FN), để trống khi mẫu số bằng 0.

Bốn đề xuất thay đổi nằm trong `review.csv` với kind=label_change. Các tệp ground-truth và kết quả công cụ ban đầu trong từng dự án được giữ nguyên. Đường dẫn nguồn tương đối theo thư mục gốc dự án tương ứng trong springboot-corpus.
