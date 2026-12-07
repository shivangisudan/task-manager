package parser;

import model.ParsedTask;

/**
 * Turns plain English into a structured task. Plug in another parser by
 * implementing this interface (Strategy pattern) and passing it through
 * ParserFactory or straight to the service.
 */
public interface TaskParser {
    /**
     * @param text  the plain-English request
     * @param today today's date as ISO yyyy-MM-dd, so "next Friday" can be resolved
     */
    ParsedTask parse(String text, String today);
}
