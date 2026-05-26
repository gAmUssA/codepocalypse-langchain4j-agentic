package io.gamov.jclaw.obs;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * A self-contained companion to LangChain4j's {@code HtmlReportGenerator}: the framework
 * report renders the system topology and execution history, but (in {@code 1.15.0-beta25})
 * carries no token figures — so this writes the <b>token + latency breakdown</b> that the
 * {@link UsageTracker} collected, one row per agent plus a run total.
 *
 * <p>For this demo it makes the multi-provider cost story concrete: which phase (and which
 * model) actually spent the tokens. Pure string-building, no dependencies.
 */
public final class UsageHtmlReport {

    private UsageHtmlReport() {
    }

    /**
     * Write the breakdown to {@code path}.
     *
     * @param title      page heading
     * @param perAgent   per-agent totals (e.g. {@link UsageTracker#perAgentTotals()})
     * @param modelLabel agent name → model label for the Model column (return "" if unknown)
     * @param total      the run total (e.g. {@link UsageTracker#total()})
     */
    public static void write(Path path, String title, Map<String, UsageTracker.Usage> perAgent,
                             UnaryOperator<String> modelLabel, UsageTracker.Usage total) throws IOException {
        Files.writeString(path, html(title, perAgent, modelLabel, total), StandardCharsets.UTF_8);
    }

    static String html(String title, Map<String, UsageTracker.Usage> perAgent,
                       UnaryOperator<String> modelLabel, UsageTracker.Usage total) {
        // Most expensive phase first — that's the interesting one on stage.
        List<Map.Entry<String, UsageTracker.Usage>> rows = perAgent.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, UsageTracker.Usage> e) ->
                                                          e.getValue().totalTokens()).reversed())
                .collect(Collectors.toList());

        StringBuilder body = new StringBuilder();
        for (Map.Entry<String, UsageTracker.Usage> e : rows) {
            UsageTracker.Usage u = e.getValue();
            double pct = total.totalTokens() == 0 ? 0 : 100.0 * u.totalTokens() / total.totalTokens();
            body.append("<tr>")
                .append(td(esc(e.getKey()), "agent"))
                .append(td(esc(safeLabel(modelLabel, e.getKey())), "model"))
                .append(tdNum(u.calls()))
                .append(tdNum(u.inputTokens()))
                .append(tdNum(u.outputTokens()))
                .append(tdNum(u.totalTokens()))
                .append(td(bar(pct), "barcell"))
                .append(td(String.format("%.1fs", u.seconds()), "num"))
                .append("</tr>\n");
        }

        String totalRow = "<tr class=\"total\">"
                + td("TOTAL", "agent")
                + td("", "model")
                + tdNum(total.calls())
                + tdNum(total.inputTokens())
                + tdNum(total.outputTokens())
                + tdNum(total.totalTokens())
                + td("", "barcell")
                + td(String.format("%.1fs", total.seconds()), "num")
                + "</tr>\n";

        String when = ZonedDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        return "<!DOCTYPE html>\n<html lang=\"en\"><head><meta charset=\"utf-8\">\n"
                + "<title>" + esc(title) + "</title>\n<style>\n"
                + "  body{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;"
                + "background:#f8faf9;color:#1a1a2e;margin:0;line-height:1.5;}\n"
                + "  .bar{background:linear-gradient(135deg,#205d3b,#2e8555);color:#fff;padding:14px 32px;}\n"
                + "  .bar h1{font-size:20px;margin:0;font-weight:600;}\n"
                + "  .bar .sub{font-size:13px;opacity:.8;}\n"
                + "  .wrap{padding:28px 32px;}\n"
                + "  table{border-collapse:collapse;width:100%;background:#fff;border:1px solid #e2e8f0;border-radius:8px;overflow:hidden;}\n"
                + "  th,td{padding:9px 14px;text-align:left;border-bottom:1px solid #eef2f1;font-size:14px;}\n"
                + "  th{background:#f0f4f2;font-weight:600;color:#4a5568;}\n"
                + "  td.num,th.num{text-align:right;font-variant-numeric:tabular-nums;}\n"
                + "  td.model{color:#718096;}\n"
                + "  tr.total td{font-weight:700;background:#f0f4f2;border-top:2px solid #2e8555;}\n"
                + "  .pbar{height:9px;background:#e2e8f0;border-radius:5px;overflow:hidden;min-width:90px;}\n"
                + "  .pbar>span{display:block;height:100%;background:#2e8555;}\n"
                + "  .pct{font-size:11px;color:#718096;margin-left:6px;}\n"
                + "</style></head><body>\n"
                + "<div class=\"bar\"><h1>" + esc(title) + "</h1>"
                + "<div class=\"sub\">token &amp; latency breakdown · " + when + "</div></div>\n"
                + "<div class=\"wrap\">\n<table>\n<thead><tr>"
                + "<th>Agent</th><th>Model</th><th class=\"num\">Calls</th>"
                + "<th class=\"num\">Input</th><th class=\"num\">Output</th><th class=\"num\">Total tok</th>"
                + "<th>Share</th><th class=\"num\">Time</th></tr></thead>\n<tbody>\n"
                + body + totalRow
                + "</tbody></table>\n</div></body></html>\n";
    }

    private static String safeLabel(UnaryOperator<String> modelLabel, String agent) {
        if (modelLabel == null) {
            return "";
        }
        String label = modelLabel.apply(agent);
        return label == null ? "" : label;
    }

    private static String bar(double pct) {
        long w = Math.round(Math.max(0, Math.min(100, pct)));
        return "<div class=\"pbar\"><span style=\"width:" + w + "%\"></span></div>"
                + "<span class=\"pct\">" + String.format("%.0f%%", pct) + "</span>";
    }

    private static String td(String content, String cls) {
        return "<td class=\"" + cls + "\">" + content + "</td>";
    }

    private static String tdNum(long n) {
        return "<td class=\"num\">" + String.format("%,d", n) + "</td>";
    }

    private static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
