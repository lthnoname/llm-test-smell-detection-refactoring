# S01 — Đánh giá JNose sơ bộ

Nguồn dự đoán là `results/jnose/S01/S01-JNose-result-by-class.csv` (By ClassTest, phân cách bằng dấu chấm phẩy). Đã đối chiếu tên lớp và đường dẫn tương đối với 25 lớp trong `results/S01/ground-truth.csv`.

Đơn vị là cặp lớp–smell. Nhãn ground truth của lớp bằng 1 nếu có ít nhất một method được gán nhãn 1 cho smell đó. Dự đoán JNose bằng 1 khi số lượt báo của lớp lớn hơn 0. Chỉ số không đánh giá vị trí method. Ground truth hiện là nhãn sơ bộ, cần review độc lập.

Precision và Recall để trống khi mẫu số bằng 0. F1 tính bằng 2TP/(2TP+FP+FN), để trống nếu mẫu số bằng 0.
