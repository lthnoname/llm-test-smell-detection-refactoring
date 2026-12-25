# Rà soát 114 ca chưa xác minh

Phạm vi là 114 cặp chiến lược và ca có trạng thái `UNVERIFIED` trong
`../final-evaluation/case-outcomes.csv`. Tệp `original-114.csv` lưu nguyên
trạng thái lúc bắt đầu. `review-114.csv` ghi kết quả chạy chẩn đoán riêng.
Không thay đổi kết quả đầu ra LLM hoặc bảng đánh giá chính.

## Kết quả chạy lại

| Dự án | Ca | PASS cả hai lượt | Lỗi biên dịch | Điều kiện |
|---|---:|---:|---:|---|
| S01 | 15 | 15 | 0 | PostgreSQL tạm, dữ liệu identity và archive tổng hợp |
| S02 | 3 | 3 | 0 | HTTP tỷ giá giả lập trên loopback |
| S03 | 21 | 19 | 2 | PostgreSQL tạm qua `TEST_DB_URL` |
| S06 | 69 | 69 | 0 | Bỏ bước kiểm tra định dạng trong lượt chẩn đoán |
| S09 | 6 | 5 | 1 | Thêm mock `CacheManager` vào fixture của cả hai lượt |
| **Tổng** | **114** | **111** | **3** | |

PASS yêu cầu test liên quan vượt qua ở cả mã gốc và mã sửa trong điều kiện
ghi trong bảng. S02 chưa xác minh dịch vụ tỷ giá thật. S09 chưa vượt qua
với fixture gốc. S06 vẫn có lỗi định dạng khi chạy quy trình mặc định.
Lượt riêng sau định dạng trong `../verification/supplemental-S06-formatted-all/`
đã PASS 69/69. Có 18 bản định dạng thay đổi được lưu riêng.

Ba lỗi biên dịch của đầu ra LLM là few-shot S03-070, zero-shot S03-072
và few-shot S09-170. Các bản sửa riêng tương ứng đã PASS cả hai lượt
với 9/9, 12/12 và 13/13 test trong môi trường chẩn đoán tương ứng.
Bản S03-072 dùng Hamcrest `DescribedAs` để giữ mô tả và matcher.
Lần sửa S03-072 đầu tiên vẫn lỗi biên dịch, được giữ ở
`attempts/S03-072-v1/` cùng log `../verification/supplemental-S03-blog/`.

## Bản bổ sung

`supplemental-review.csv` lưu riêng trạng thái 30 bản trước đây và bản
S03-072 mới. Trước rà soát có 28/30 PASS. Sau chạy lại S03-070 và
S09-170 trong môi trường tương ứng, cả 30/30 bản cũ có lượt ghép cặp
PASS. Tính thêm S03-072 mới là 31/31 bản bổ sung có lượt PASS theo
điều kiện đã ghi. Đây là số liệu bổ sung, không cộng vào 111 ca đầu ra gốc.

Mã sửa nằm ở `../supplemental-corrections/`. Bản vá fixture S09 nằm ở
`fixtures/S09-cache-manager.patch` và chỉ áp dụng trong checkout tạm.
Log và CSV từng lượt nằm ở `../verification/`, theo tên lượt trong hai
bảng CSV của thư mục này.

## Tái lập

Chạy từ thư mục gốc của workspace bằng Python và các công cụ build của dự án.
Docker cần hoạt động cho S01 và S03. S01 dùng cổng loopback 15432 và
15433; các script chỉ dừng container do chính chúng tạo.

```powershell
python tools/verify_s01_identity_isolated.py
python tools/verify_s01_g11_isolated.py
python tools/verify_s02_rates_stub.py
python tools/verify_s03_postgres_isolated.py
python tools/verify_s03_postgres_isolated.py --blog-supplement
python tools/verify_refactoring_study.py --run-id refactor-20261225-02 --projects S06 --cases S06-107 S06-108 --tag example-S06 --skip-format-validation
python tools/verify_refactoring_study.py --run-id refactor-20261225-02 --projects S09 --cases S09-169 S09-170 --tag diagnostic-S09-cache-fixture --s09-cache-fixture
python tools/summarize_unverified_review.py
```

Lệnh S06 ở trên là ví dụ hai ca. Để chạy toàn bộ 69 ca S06, bỏ
`--cases S06-107 S06-108` và dùng `--tag diagnostic-S06-skip-format`.
Việc chạy lại cùng tag ghi đè log của tag đó. Dùng tag mới nếu cần giữ log cũ.

## Giới hạn

PASS cho biết các test đã chạy vượt qua trong cấu hình đã ghi. Chưa có
chứng minh tương đương ngữ nghĩa hay xác nhận độc lập rằng smell đã được
loại bỏ. Các kết luận về smell vẫn cần rà soát assertion, luồng điều khiển
và hành vi test. Không dùng các lượt có fixture thay đổi như bằng chứng
rằng môi trường mặc định đã PASS.
