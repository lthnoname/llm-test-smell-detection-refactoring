# Kết quả refactoring S01–S09

Mỗi chiến lược có 172 ca độc lập theo cặp lớp test và smell từ nhãn sơ bộ. Các lớp có nhiều smell được xử lý thành các bản riêng.

## Mã gốc do LLM sinh

| Chiến lược | Ca | Có thay đổi | Giữ nguyên | Có thay đổi và cả hai lượt test PASS | Detector báo hết smell* |
|---|---:|---:|---:|---:|---:|
| zero-shot | 172 | 170 | 2 | 128 | 20/39 |
| few-shot | 172 | 165 | 7 | 130 | 17/39 |
| structured | 172 | 171 | 1 | 129 | 19/39 |

* Chỉ tính ca detector nhận diện smell ở mã gốc và đọc được mã sau sửa. Đây là tín hiệu công cụ, cần rà soát thủ công.

## Theo dự án

| Dự án | Ca mỗi chiến lược | Zero-shot PASS | Few-shot PASS | Structured PASS |
|---|---:|---:|---:|---:|
| S01 | 48 | 43 | 43 | 43 |
| S02 | 20 | 18 | 19 | 19 |
| S03 | 21 | 12 | 13 | 12 |
| S04 | 16 | 16 | 16 | 16 |
| S05 | 1 | 1 | 1 | 1 |
| S06 | 23 | 0 | 0 | 0 |
| S07 | 25 | 25 | 25 | 25 |
| S08 | 8 | 8 | 8 | 8 |
| S09 | 10 | 7 | 7 | 6 |

PASS trong bảng dự án tính cả ca giữ nguyên. Các trạng thái còn lại, log và cờ rà soát nằm trong `audit-results.csv` và `verification/`. Test được chạy theo nhóm lớp, nên lỗi môi trường hoặc lỗi của một lớp có thể ảnh hưởng lượt chạy nhóm.

## Bản bổ sung

`supplemental-corrections/` và `supplemental-results.csv` lưu riêng các bản sửa bổ sung. S06 có bản định dạng bằng công cụ của dự án. Bảng chính giữ nguyên đầu ra LLM. Lượt kiểm tra S06 sau định dạng nằm trong `verification/supplemental-S06-formatted-all/`.

## Giới hạn

Một số lượt chỉ biên dịch, bị chặn, bỏ qua hoặc thất bại. S07 có lượt kiểm tra tập trung riêng ở `verification/pilot-S07-154/`. Test vượt qua chưa chứng minh tương đương ngữ nghĩa. Nhãn và việc loại bỏ smell cần được rà soát trước khi dùng làm kết luận nghiên cứu. Tập nhãn dương này không có Duplicate Assert.

Xem `README.md` để tìm mã, diff, cấu hình và cách tái lập.
