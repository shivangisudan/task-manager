package parser;

import exception.BadGatewayException;
import exception.ServiceUnavailableException;

/** How the service talks to an LLM. Implementations are swappable (Strategy). */
public interface LlmClient {
    /**
     * Sends a prompt and returns the raw text reply.
     * @throws BadGatewayException when the call fails, times out, or the reply is unusable
     * @throws ServiceUnavailableException when no API key is configured
     */
    String complete(String prompt);
}
