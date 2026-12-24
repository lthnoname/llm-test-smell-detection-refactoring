# Fixture kiểm chứng detector cho S01

Fixture `ar-fixture` thuộc phạm vi thực nghiệm S01 (Movie Ticket Management System). Đây là bộ kiểm thử tổng hợp cho lớp `Calculator`, lưu trong `test-smells/ar-fixture` của repository Movie Ticket. Bộ này tách biệt với 25 lớp test của ứng dụng Movie Ticket.

## Mục đích

Kiểm tra TestSmellDetector trên 16 lớp JUnit 4 có nhãn thiết kế. Mỗi loại Assertion Roulette, Conditional Test Logic, Duplicate Assert và Magic Number Test có 3 ca positive và 1 ca negative control. Các lớp thuộc nhóm khác được tính là negative cho smell đang xét.

## Kết quả

Lần chạy `20261224-191117-561123` sử dụng source tại revision `a4cd0ee9b6217bad0e4ef29ca04a41f4c481af41`, trước các thay đổi refactoring trong fixture.

| Smell | TP | FP | FN | TN | F1 |
|---|---:|---:|---:|---:|---:|
| Assertion Roulette | 3 | 0 | 0 | 13 | 100% |
| Conditional Test Logic | 3 | 0 | 0 | 13 | 100% |
| Duplicate Assert | 3 | 0 | 0 | 13 | 100% |
| Magic Number Test | 3 | 13 | 0 | 0 | 31,58% |

Thư mục lần chạy chứa `source/`, `input.csv`, `detector.log`, `metadata.txt`, CSV đầu ra, `review.csv` và `metrics.csv`. Thư mục `junit5-control/` chứa bản chuyển đổi cú pháp JUnit 5 và kết quả detector tương ứng. Bản chuyển đổi phục vụ kiểm tra nhận diện cú pháp, chưa được xác minh bằng chạy JUnit 5.

## Phạm vi báo cáo

Chỉ số fixture được tính theo cặp lớp test–smell. Kết quả kiểm chứng công cụ được báo cáo riêng với kết quả trên 25 lớp test của ứng dụng S01. Khả năng nhận diện trên fixture chưa xác nhận độ chính xác trên các test Spring Boot của Movie Ticket.
