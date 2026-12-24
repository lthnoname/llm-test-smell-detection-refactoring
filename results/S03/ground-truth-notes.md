# S03 — Nhãn sơ bộ

Đơn vị là lớp test–smell. Một lớp có nhãn 1 khi ít nhất một test method chứa smell. Nhãn do trợ lý review source tại commit 9437cd251a80701952e3e460d5528c2d0573e16b, cần người review độc lập trước khi công bố.

Assertion Roulette tính các kiểm tra JUnit, AssertJ và statusCode/body trong phần xác minh REST Assured khi có nhiều kiểm tra thiếu thông điệp lỗi riêng. Conditional Test Logic tính nhánh và vòng lặp trong thân test, bỏ qua helper. Duplicate Assert yêu cầu kiểm tra dư thừa cùng điều kiện và trạng thái. Magic Number xem xét literal số nghiệp vụ chưa đặt tên, loại trừ mã HTTP chuẩn, chỉ số thông dụng và số bên trong chuỗi JSON.

Đối chiếu với CSV trong results/tsdetect/S03/validation-20261224-222029-519882. Detector chạy trên source-copy có chuyển đổi Text Block. Precision để trống khi không có dự đoán dương. F1 tính trực tiếp từ 2TP/(2TP+FP+FN), để trống khi mẫu số bằng 0.
