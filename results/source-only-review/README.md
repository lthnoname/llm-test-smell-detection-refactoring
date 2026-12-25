# Rà soát nhãn từ mã nguồn

Thư mục này chứa lượt rà soát cú pháp và các quyết định bổ sung của trợ lý
cho 126 lớp, tương ứng 504 cặp lớp–smell. Bộ phân tích đọc bản Java tại
revision cố định. Nhãn cũ và dự đoán không được truyền vào hàm phân tích.

Các quy tắc và quyết định đã được điều chỉnh sau khi xem một số bất đồng với
nhãn cũ. Vì vậy, đây là **nhãn đề xuất**, chưa phải ground truth được một
người đánh giá độc lập xác nhận. Mã phân tích có thể bỏ sót helper, kiểm tra
tùy biến và hành vi phụ thuộc trạng thái.

- `proposed-labels.csv` chứa nhãn đề xuất và cơ sở quyết định.
- `reference-comparison.csv` đối chiếu nhãn cũ với đề xuất.
- `evidence.jsonl` chứa bằng chứng cú pháp theo phương thức.
- `identification-metrics-proposed.csv` là phân tích độ nhạy theo nhãn đề xuất.
- `blind-review-packet.zip` chứa mã và phiếu trống, không chứa dự đoán hay nhãn
  cũ. Gửi riêng bản này cho hai người đánh giá độc lập. Lưu phiếu của từng
  người và ghi lý do thống nhất các bất đồng trước khi khóa ground truth.

Nhãn trong `results/evaluation/labels.csv` được giữ nguyên. Các kết quả
refactoring đã sinh vẫn dùng tập 172 cặp dương ban đầu.

Để tái lập, cài `tools/requirements-source-review.txt` và chạy
`python tools/source_only_smell_review.py --replace --from-snapshots`, sau đó
`python tools/finalize_source_review.py` và `python tools/package_blind_review.py`.
