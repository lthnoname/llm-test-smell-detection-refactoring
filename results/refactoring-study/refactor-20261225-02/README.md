# Thực nghiệm refactoring S01–S09

## Phạm vi

Mỗi chiến lược Zero-shot, Few-shot và Structured sử dụng cùng 172 cặp lớp test–smell
từ cột `reviewed_label` của `results/evaluation/labels.csv`. Đây là nhãn sơ bộ.
Mỗi ca bắt đầu từ mã gốc tại revision ghi trong `case-manifest.csv`. Các ca cùng
lớp và khác smell được sửa độc lập, vì vậy không thể chép tất cả kết quả vào cùng
một lớp. Không có ca Duplicate Assert trong tập nhãn dương này.

## Cách chạy

Codex CLI được gọi với mô hình và mức suy luận ghi trong `plan.json`. Zero-shot
không có ví dụ. Few-shot dùng bốn ví dụ tổng hợp cố định trong prompt. Structured
dùng quy trình rà soát có thứ tự trong prompt. Mỗi lô yêu cầu các phép thay thế
văn bản chính xác. Bộ chạy kiểm tra vị trí trước khi dựng tệp Java đầy đủ. Các
lần thử và phản hồi được giữ trong thư mục `batches` của từng dự án. Bản diff
nằm cạnh thư mục mã của từng ca. Những lô được phục hồi có cờ `recovered`.
Khi một sửa đổi chỉ thêm thông báo vào một assertion lặp giống hệt, bộ phục hồi
neo sửa đổi vào lần xuất hiện còn lại đầu tiên. Cần xem lại vị trí này khi rà soát.
Một số tệp có đường dẫn dài được lưu trực tiếp dưới thư mục mã của ca.

## Kết quả và xác minh

- `final-evaluation/FINAL-REPORT.md` và `final-evaluation/strategy-comparison.csv`
  tổng hợp so sánh sau lượt kiểm thử S07. `case-outcomes.csv` và
  `review-queue.csv` ghi bằng chứng theo ca cùng cờ cần xem xét.
- `verification/inherited-S07/` kiểm tra 12 ca sửa lớp trừu tượng qua các
  lớp kế thừa cụ thể. Bảng audit ưu tiên bằng chứng này cho các ca tương ứng.
- Nhãn đề xuất và gói rà soát độc lập nằm trong `results/source-only-review/`.
  Nhãn đề xuất chưa được người đánh giá độc lập xác nhận.

- `generation-results.csv` và `generation-summary.csv` ghi trạng thái sinh mã.
- `verification/all-<dự án>/verification.csv` ghi kết quả chạy test
  trong checkout tạm. `BLOCKED`, `BASELINE_FAIL`, `COMPILE_FAIL`, `COMPILED_TESTS_NOT_RUN` và
  `NOT_RUN` không được tính là test đã vượt qua. Log đi kèm từng lượt chạy.
  Các thư mục xác minh khác là các lượt thử môi trường ban đầu.
  Với S04 và S08, các lượt `all-S04-v2` và `all-S08-v2` được ưu tiên khi
  tổng hợp. S08 dùng giá trị JWT giả trong phiên chạy test. S04 dùng JDK 17.
- `detector/target-smell-comparison.csv` chứa tín hiệu TestSmellDetector trước
  và sau sửa. Khi detector không nhận diện smell ở mã gốc, kết quả loại bỏ được
  ghi `UNDETERMINED`. Detector có giới hạn với JUnit 5 và API kiểm tra khác.
  Log và CSV thô được nén trong `detector/raw-detector-evidence.zip`.
- `audit-results.csv` tổng hợp bằng chứng và cờ cần xem xét. Việc test vượt qua
  không tự chứng minh smell đã hết hoặc ngữ nghĩa được bảo toàn. Cần rà soát
  độc lập trước khi chốt số liệu nghiên cứu.
- `results-summary.csv` và `results-summary-by-smell.csv` tổng hợp theo dự án
  và smell. Các lượt kiểm thử có giới hạn thời gian. Một số test phụ thuộc Docker
  hoặc dịch vụ bên ngoài.
- `supplemental-corrections/` chứa các bản sửa bổ sung riêng cho lỗi phát hiện
  khi kiểm tra. Chúng không được tính vào kết quả LLM gốc. Kết quả kiểm thử
  các bản này nằm trong thư mục `verification/supplemental-*`.
  `supplemental-results.csv` tổng hợp trạng thái các bản bổ sung. S06 có bản
  định dạng bằng công cụ của dự án, được kiểm tra riêng trong
  `verification/supplemental-S06-formatted-all`. Các lượt `pilot-*` chỉ kiểm tra
  ca được chọn và không thay thế kết quả gốc của toàn dự án.

Các repository trong `springboot-corpus` được giữ nguyên. Mỗi bản sửa được lưu
trong `results/<strategy>/<project>/refactoring/runs/refactor-20261225-02/`.
Các lượt thử cũ và lỗi môi trường được giữ làm bằng chứng.

## Tái lập

Từ thư mục gốc, chạy `python tools/run_refactoring_edits.py run` để tiếp tục các
lô còn thiếu, sau đó `python tools/repair_refactoring_batches.py` để phục hồi
ca chưa khớp. Bước xác minh dùng `tools/watch_refactoring_verification.py` hoặc
`tools/verify_refactoring_study.py`. Với S04 cần truyền `--java17` đến JDK 17.
S02 dùng JDK 8, tắt JaCoCo và chạy Maven không fork để tương thích môi trường.
Cuối cùng chạy `tools/summarize_refactoring_study.py --run-id refactor-20261225-02`,
`tools/check_refactoring_smells.py` và `tools/audit_refactoring_study.py`.
Sau khi xác minh bản bổ sung, chạy thêm
`python tools/summarize_refactoring_supplements.py`.

## Phạm vi bản lưu trong Git

Kết quả chính, mã sinh, prompt và phản hồi cuối mỗi lô, cùng các lượt xác minh
được sử dụng trong báo cáo được lưu trong Git. Các lần thử trùng lặp, log theo
dõi, dữ liệu detector thô và lượt thử môi trường cũ được giữ cục bộ. Log xác
minh được che đường dẫn máy cá nhân trước khi lưu trong Git. Bản log gốc đã
che được lưu cục bộ trong `.local-evidence/original-verification-logs.zip`.

Xem `unverified-review/README.md` và `unverified-review/supplemental-review.csv`
cho kết quả rà soát 114 ca và các lượt bổ sung mới hơn. Bảng chính vẫn giữ
nguyên đầu ra LLM và điều kiện đánh giá ban đầu.

## Nguồn gốc prompt theo lô

`batch-prompt-provenance.csv` ghi hash SHA-256 với xuống dòng LF cho prompt
ban đầu và phản hồi cuối. Khi chạy lại một lô, prompt ở thư mục batch có thể
là prompt ban đầu. Prompt khớp hash trong trạng thái lô được lưu tại
`batch-provenance/`. Với lô phục hồi, thư mục này lưu các prompt và phản hồi
đầu vào phục hồi. Phản hồi cuối có thể đã được chuẩn hóa hoặc ghép từ nhiều
lần thử theo `tools/repair_refactoring_batches.py`.
