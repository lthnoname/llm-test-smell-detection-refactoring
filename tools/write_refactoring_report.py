"""Write a compact human-readable report from the refactoring audit CSVs."""
from collections import Counter

from run_refactoring_study import STUDY, REPOS, STRATEGIES, read_csv


def main():
    plan = STUDY / "refactor-20261225-02"
    rows = read_csv(plan / "audit-results.csv")
    summary = {r["strategy"]: r for r in read_csv(plan / "results-summary.csv") if r["project"] == "ALL"}
    lines = ["# Kết quả refactoring S01–S09", "",
             "Mỗi chiến lược có 172 ca độc lập theo cặp lớp test và smell từ nhãn sơ bộ. "
             "Các lớp có nhiều smell được xử lý thành các bản riêng.", "",
             "## Mã gốc do LLM sinh", "",
             "| Chiến lược | Ca | Có thay đổi | Giữ nguyên | Có thay đổi và cả hai lượt test PASS | Detector báo hết smell* |",
             "|---|---:|---:|---:|---:|---:|"]
    for strategy in STRATEGIES:
        group = [r for r in rows if r["strategy"] == strategy]
        paired = sum(r["generation"] == "refactored" and r["baseline_test"] == "PASS"
                     and r["refactored_test"] == "PASS" for r in group)
        s = summary[strategy]
        lines.append(f'| {strategy} | {len(group)} | {s["changed"]} | {s["unchanged"]} | {paired} | '
                     f'{s["detector_target_absent"]}/{s["detector_evaluable"]} |')
    lines += ["", "* Chỉ tính ca detector nhận diện smell ở mã gốc và đọc được mã sau sửa. "
              "Đây là tín hiệu công cụ, cần rà soát thủ công.", "", "## Theo dự án", "",
              "| Dự án | Ca mỗi chiến lược | Zero-shot PASS | Few-shot PASS | Structured PASS |",
              "|---|---:|---:|---:|---:|"]
    for project in REPOS:
        group = [r for r in rows if r["project"] == project]
        counts = Counter(r["strategy"] for r in group if r["baseline_test"] == "PASS" and r["refactored_test"] == "PASS")
        lines.append(f'| {project} | {len(group) // len(STRATEGIES)} | ' + " | ".join(str(counts[s]) for s in STRATEGIES) + " |")
    lines += ["", "PASS trong bảng dự án tính cả ca giữ nguyên. Các trạng thái còn lại, log và cờ rà soát "
              "nằm trong `audit-results.csv` và `verification/`. Test được chạy theo nhóm lớp, "
              "nên lỗi môi trường hoặc lỗi của một lớp có thể ảnh hưởng lượt chạy nhóm.", "",
              "## Bản bổ sung", "",
              "`supplemental-corrections/` và `supplemental-results.csv` lưu riêng các bản sửa bổ sung. "
              "S06 có bản định dạng bằng công cụ của dự án. Bảng chính giữ nguyên đầu ra LLM. "
              "Lượt kiểm tra S06 sau định dạng nằm trong `verification/supplemental-S06-formatted-all/`.", "",
              "## Giới hạn", "",
              "Một số lượt chỉ biên dịch, bị chặn, bỏ qua hoặc thất bại. S07 có lượt kiểm tra tập trung "
              "riêng ở `verification/pilot-S07-154/`. Test vượt qua chưa chứng minh tương đương ngữ nghĩa. "
              "Nhãn và việc loại bỏ smell cần được rà soát trước khi dùng làm kết luận nghiên cứu. "
              "Tập nhãn dương này không có Duplicate Assert.", "",
              "Xem `README.md` để tìm mã, diff, cấu hình và cách tái lập.", ""]
    (plan / "RESULTS.md").write_text("\n".join(lines), encoding="utf-8")


if __name__ == "__main__":
    main()
