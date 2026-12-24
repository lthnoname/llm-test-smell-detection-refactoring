# S02 — Nhãn sơ bộ

Đơn vị là lớp test–smell. Nhãn 1 khi ít nhất một test method trong lớp có smell. Source được đọc tại commit 6bb2cf9ddbca980b664d3edbb6ff775d75369278. Nhãn do trợ lý đánh giá, cần review độc lập trước khi công bố.

Assertion Roulette tính nhiều assertion JUnit hoặc kiểm tra andExpect trong một test mà thiếu thông điệp lỗi riêng. Không tính verify của Mockito. Conditional Test Logic xét if/for/while/switch trong thân test. Duplicate Assert xét các kiểm tra dư thừa cùng điều kiện và trạng thái. Magic Number xét literal số nghiệp vụ chưa đặt tên trong thân test, gồm thời gian chờ; bỏ qua chỉ số thông dụng, số trong chuỗi và helper.

Đối chiếu với results/tsdetect/S02/Output_TestSmellDetection_1798121019702.csv. Precision hoặc Recall để trống khi mẫu số bằng 0. F1 = 2TP/(2TP+FP+FN), để trống khi mẫu số bằng 0.
