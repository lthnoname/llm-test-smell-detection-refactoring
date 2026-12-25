# Đánh giá Identification S01–S09

`comparison.csv` tổng hợp 5 phương pháp trên toàn bộ 504 cặp lớp–smell.
`metrics.csv` có kết quả theo dự án, phương pháp và smell. `ALL` biểu thị
gộp số đếm trước khi tính chỉ số. `decisions.csv` lưu 2.520 quyết định
để đối chiếu từng nhãn và nguồn.

## Cách tính

Nhãn tham chiếu là `reviewed_label` trong `results/evaluation/labels.csv`.
Nhãn này bao gồm 4 đề xuất điều chỉnh đã ghi trong `results/evaluation/review.csv`.
Mỗi lớp có 4 cặp lớp–smell. Dự đoán dương của công cụ là số lần báo lớn hơn 0.
Kết quả LLM lấy từ `response.json` và được đối chiếu với `predictions.csv`.
Ba lượt chạy LLM được cố định bằng ID trong `tools/evaluate_identification.py`.

Precision = TP / (TP + FP). Recall = TP / (TP + FN).
F1 = 2TP / (2TP + FP + FN). Ô trống biểu thị mẫu số bằng 0.
Hàng `ALL` sử dụng phép gộp số đếm (micro), không lấy trung bình các dự án.

## Giới hạn

Nhãn tham chiếu còn sơ bộ và chưa được người đánh giá độc lập xác nhận.
Không có nhãn dương cho Duplicate Assert trong tập tham chiếu này. Vì vậy
không thể ước lượng recall của smell đó từ bộ dữ liệu hiện tại.

Metadata của các lượt LLM chưa ghi đầy đủ phiên bản và cấu hình sinh.
Lượt Structured ghi nhận có hỗ trợ phân tích cú pháp cục bộ. Nhãn tham chiếu
cũng được rà soát có trợ lý, nên có nguy cơ thiên lệch chung giữa cách tạo nhãn
và cách dự đoán. Các chỉ số hiện tại phù hợp cho phân tích sơ bộ.

Tái tạo từ thư mục gốc bằng `python tools/evaluate_identification.py`.
Nếu thư mục kết quả đã tồn tại, dùng `--replace` để ghi lại ba bảng CSV.
