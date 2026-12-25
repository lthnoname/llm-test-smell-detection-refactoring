# Tổng hợp thực nghiệm S01–S09

## Identification

F1 micro trên 504 cặp lớp–smell. Cột đề xuất dùng lượt rà soát có trợ lý, chưa được người độc lập xác nhận.

| Phương pháp | F1 nhãn trước | F1 nhãn đề xuất |
|---|---:|---:|
| TestSmellDetector | 0.3145 | 0.3133 |
| JNose | 0.6316 | 0.6292 |
| zero-shot | 0.9913 | 0.9884 |
| few-shot | 0.9825 | 0.9854 |
| structured | 0.9914 | 0.9943 |

Nhãn đề xuất khác nhãn trước ở một cặp. Quy tắc đã được điều chỉnh sau khi xem bất đồng, nên các số liệu này có nguy cơ thiên lệch. Phiếu rà soát mù nằm ở `results/source-only-review/blind-review-packet.zip`. Không có nhãn dương Duplicate Assert để ước lượng recall cho smell đó.

## Refactoring

Bảng dùng đầu ra LLM gốc, với 172 ca theo nhãn trước cho mỗi chiến lược. Tín hiệu hết smell dựa trên quy tắc cú pháp, cần kiểm tra ngữ nghĩa.

| Chiến lược | Có sửa | Có sửa và test hai lượt PASS | Có thể đánh giá smell | Tín hiệu hết smell | PASS và tín hiệu hết smell |
|---|---:|---:|---:|---:|---:|
| zero-shot | 170 | 128 | 136 | 76 | 59 |
| few-shot | 165 | 130 | 137 | 81 | 66 |
| structured | 171 | 129 | 130 | 71 | 54 |

Hai lượt PASS là test liên quan ở mã gốc và mã sửa đều vượt qua. Cột cuối tính cả ca giữ nguyên nếu đủ điều kiện. Các ca không đánh giá được không nằm trong mẫu số của tín hiệu hết smell. Test PASS chưa chứng minh bảo toàn hành vi. Cần xem cờ giảm assertion, giảm test và smell mới trong `case-outcomes.csv`.

Kết quả S07 chạy lại nằm trong `verification/all-S07-v2/`. 12 ca lớp trừu tượng được chạy qua các lớp kế thừa trong `verification/inherited-S07/`. Bản định dạng S06 và các sửa bổ sung được báo riêng trong `../supplemental-results.csv` với 28/30 ca PASS cả hai lượt. Các bản này không gộp vào bảng đầu ra LLM.

## Phạm vi và giới hạn

Nhãn đề xuất có 173 cặp dương, trong khi refactoring dùng 172 cặp dương của nhãn trước. Cặp dương mới chưa có kết quả refactoring trong bảng. Cần khóa nhãn độc lập trước khi chốt kết luận nghiên cứu.

Chi tiết theo dự án và smell nằm trong `summary.csv`. Các trường hợp lỗi, bỏ qua, chỉ biên dịch và bị chặn được giữ riêng trong `case-outcomes.csv` và `../verification/`.

## Rà soát bổ sung

Sau báo cáo trên, 114 ca `UNVERIFIED` được chạy chẩn đoán trong môi trường
riêng. Có 111 ca PASS ghép cặp và 3 ca lỗi biên dịch có bản sửa bổ sung PASS.
Các bản bổ sung đạt 30/30 bản cũ và 31/31 khi tính thêm bản mới theo điều kiện
xác minh tương ứng. Xem `../unverified-review/README.md` để biết giới hạn
của từng môi trường. Kết quả chẩn đoán chưa thay đổi bảng chính ở trên.
