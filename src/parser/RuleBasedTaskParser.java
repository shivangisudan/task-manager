package parser;

import java.time.LocalDate;
import model.ParsedTask;

/**
 * Offline parser using plain String methods. Handles "tomorrow",
 * "every month" / "every week" and a day-of-month like "1st".
 */
public final class RuleBasedTaskParser implements TaskParser {

    @Override
    public ParsedTask parse(String text, String today) {
        String lower = text.toLowerCase();
        LocalDate base = LocalDate.parse(today);

        String dueDate = null;
        if (lower.contains("tomorrow")) {
            dueDate = base.plusDays(1).toString();
        } else if (lower.contains("today")) {
            dueDate = base.toString();
        } else {
            Integer day = dayOfMonth(lower);
            if (day != null) {
                LocalDate candidate = base.withDayOfMonth(Math.min(day, base.lengthOfMonth()));
                if (candidate.isBefore(base)) {
                    candidate = candidate.plusMonths(1);
                    candidate = candidate.withDayOfMonth(Math.min(day, candidate.lengthOfMonth()));
                }
                dueDate = candidate.toString();
            }
        }

        String recurrence = null;
        if (lower.contains("every month") || lower.contains("monthly")) {
            recurrence = "every month";
        } else if (lower.contains("every week") || lower.contains("weekly")) {
            recurrence = "every week";
        } else if (lower.contains("every day") || lower.contains("daily")) {
            recurrence = "every day";
        }

        String title = text.strip();
        if (title.toLowerCase().startsWith("remind me to ")) {
            title = title.substring("remind me to ".length());
        }
        // Drop the time words from the title; they live in dueDate/recurrence.
        title = title.replaceAll("(?i)\\s*\\bon the\\s+\\d{1,2}(st|nd|rd|th)\\b", "")
                .replaceAll("(?i)\\s*\\bof every (day|week|month)\\b", "")
                .replaceAll("(?i)\\s*\\b(every (day|week|month)|daily|weekly|monthly)\\b", "")
                .replaceAll("(?i)\\s*\\b(tomorrow|today)\\b", "")
                .trim();
        if (!title.isEmpty()) {
            title = Character.toUpperCase(title.charAt(0)) + title.substring(1);
        }

        return new ParsedTask(title, text.strip(), dueDate, recurrence);
    }

    /** Finds a day-of-month mention like "on the 1st" or "15th". */
    private static Integer dayOfMonth(String lower) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("\\b(\\d{1,2})(st|nd|rd|th)\\b").matcher(lower);
        if (m.find()) {
            int day = Integer.parseInt(m.group(1));
            if (day >= 1 && day <= 31) return day;
        }
        return null;
    }
}
