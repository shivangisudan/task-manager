package parser;

/**
 * Picks the parser: the LLM parser when an API key is present, the
 * rule-based one otherwise (Factory + Strategy). The service does not
 * care which parser it receives.
 */
public final class ParserFactory {

    private ParserFactory() {}

    public static TaskParser defaultParser() {
        if (HttpLlmClient.hasApiKey()) {
            return new LlmTaskParser(new HttpLlmClient());
        }
        return new RuleBasedTaskParser();
    }

    public static BreakdownStrategy defaultBreakdownStrategy() {
        if (HttpLlmClient.hasApiKey()) {
            return new LlmBreakdownStrategy(new HttpLlmClient());
        }
        return new RuleBasedBreakdownStrategy();
    }
}
