package parser;

import exception.BadGatewayException;
import java.util.function.Function;

/** Test fake that returns bad output (empty title, impossible date, malformed text) or throws. */
public final class FaultyLlmClient implements LlmClient {

    private final Function<String, String> script;

    private FaultyLlmClient(Function<String, String> script) {
        this.script = script;
    }

    public static FaultyLlmClient returning(String badReply) {
        return new FaultyLlmClient(prompt -> badReply);
    }

    public static FaultyLlmClient throwing() {
        return new FaultyLlmClient(prompt -> {
            throw new BadGatewayException("LLM call failed: simulated outage");
        });
    }

    @Override
    public String complete(String prompt) {
        return script.apply(prompt);
    }
}
