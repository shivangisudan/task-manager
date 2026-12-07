package parser;

import java.util.function.Function;

/** Test fake: returns whatever the supplied script produces. Needs no key or network. */
public final class FakeLlmClient implements LlmClient {

    private final Function<String, String> script;
    private int calls = 0;

    public FakeLlmClient(Function<String, String> script) {
        this.script = script;
    }

    @Override
    public String complete(String prompt) {
        calls++;
        return script.apply(prompt);
    }

    /** How many times the fake was actually called (idempotency tests check this). */
    public int getCalls() { return calls; }
}
