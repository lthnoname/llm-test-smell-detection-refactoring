"""Generate the study comparison after refreshing the verification audit."""
import csv
from collections import Counter

from run_refactoring_study import ROOT, STUDY, STRATEGIES, read_csv

PLAN = STUDY / "refactor-20261225-02"
OUT = PLAN / "final-evaluation"


def main():
    if not (PLAN / "verification/all-S07-v2/verification.csv").is_file():
        raise SystemExit("S07 v2 verification is incomplete")
    outcomes = read_csv(OUT / "case-outcomes.csv")
    summary = [r for r in read_csv(OUT / "summary.csv") if r["project"] == r["smell"] == "ALL"]
    old = {r["method"]: r for r in read_csv(ROOT / "results/evaluation/identification/comparison.csv")}
    new = {r["method"]: r for r in read_csv(ROOT / "results/source-only-review/identification-metrics-proposed.csv")
           if r["project"] == r["smell"] == "ALL"}
    supplements = read_csv(PLAN / "supplemental-results.csv")
    supplemental_pass = sum(r["baseline"] == r["refactored"] == "PASS" for r in supplements)
    lines = ["# Tổng hợp thực nghiệm S01–S09", "",
             "## Identification", "",
             "F1 micro trên 504 cặp lớp–smell. Cột đề xuất dùng lượt rà soát có trợ lý, "
             "chưa được người độc lập xác nhận.", "",
             "| Phương pháp | F1 nhãn trước | F1 nhãn đề xuất |", "|---|---:|---:|"]
    for method in old:
        lines.append(f'| {method} | {float(old[method]["F1"]):.4f} | {float(new[method]["F1"]):.4f} |')
    lines += ["", "Nhãn đề xuất khác nhãn trước ở một cặp. Quy tắc đã được điều chỉnh sau khi "
              "xem bất đồng, nên các số liệu này có nguy cơ thiên lệch. Phiếu rà soát mù nằm ở "
              "`results/source-only-review/blind-review-packet.zip`. Không có nhãn dương "
              "Duplicate Assert để ước lượng recall cho smell đó.", "",
              "## Refactoring", "",
              "Bảng dùng đầu ra LLM gốc, với 172 ca theo nhãn trước cho mỗi chiến lược. "
              "Tín hiệu hết smell dựa trên quy tắc cú pháp, cần kiểm tra ngữ nghĩa.", "",
              "| Chiến lược | Có sửa | Có sửa và test hai lượt PASS | Có thể đánh giá smell | Tín hiệu hết smell | PASS và tín hiệu hết smell |",
              "|---|---:|---:|---:|---:|---:|"]
    table = []
    for s in STRATEGIES:
        group = [r for r in outcomes if r["strategy"] == s]
        stat = next(r for r in summary if r["strategy"] == s)
        changed_pass = sum(r["generation"] == "refactored" and r["behavior"] == "PAIRED_PASS" for r in group)
        lines.append(f'| {s} | {stat["changed"]} | {changed_pass} | {stat["removal_evaluable"]} | '
                     f'{stat["candidate_removed"]} | {stat["paired_pass_and_candidate_removed"]} |')
        table.append(dict(strategy=s, cases=stat["cases"], changed=stat["changed"], changed_paired_pass=changed_pass,
                          removal_evaluable=stat["removal_evaluable"], candidate_removed=stat["candidate_removed"],
                          paired_pass_and_candidate_removed=stat["paired_pass_and_candidate_removed"],
                          regression_candidates=stat["regression_candidate"], undetermined=stat["undetermined"]))
    lines += ["", "Hai lượt PASS là test liên quan ở mã gốc và mã sửa đều vượt qua. "
              "Cột cuối tính cả ca giữ nguyên nếu đủ điều kiện. Các ca không đánh giá được "
              "không nằm trong mẫu số của tín hiệu hết smell. Test PASS chưa chứng minh "
              "bảo toàn hành vi. Cần xem cờ giảm assertion, giảm test và smell mới trong "
              "`case-outcomes.csv`.", "",
              "Kết quả S07 chạy lại nằm trong `verification/all-S07-v2/`. "
              "12 ca lớp trừu tượng được chạy qua các lớp kế thừa trong `verification/inherited-S07/`. "
              "Bản định dạng S06 và các sửa bổ sung được báo riêng trong "
              f"`../supplemental-results.csv` với {supplemental_pass}/{len(supplements)} ca PASS "
              "cả hai lượt. Các bản này không gộp vào bảng đầu ra LLM.", "",
              "## Phạm vi và giới hạn", "",
              "Nhãn đề xuất có 173 cặp dương, trong khi refactoring dùng 172 cặp dương "
              "của nhãn trước. Cặp dương mới chưa có kết quả refactoring trong bảng. "
              "Cần khóa nhãn độc lập trước khi chốt kết luận nghiên cứu.", "",
              "Chi tiết theo dự án và smell nằm trong `summary.csv`. "
              "Các trường hợp lỗi, bỏ qua, chỉ biên dịch và bị chặn được giữ riêng "
              "trong `case-outcomes.csv` và `../verification/`.\n"]
    with (OUT / "strategy-comparison.csv").open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(table[0]))
        w.writeheader()
        w.writerows(table)
    (OUT / "FINAL-REPORT.md").write_text("\n".join(lines), encoding="utf-8")
    print(f"Final report saved to {OUT}")


if __name__ == "__main__":
    main()
