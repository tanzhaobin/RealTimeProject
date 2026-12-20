package tvbroadcasting.service;

import java.util.List;
import tvbroadcasting.model.Channel;
import tvbroadcasting.model.EmergencyAlert;

/**
 * Asks the administrator what should happen to the interrupted programme.
 * The Swing interface implements this with a dialog; tests implement it directly.
 */
@FunctionalInterface
public interface EmergencyDecisionHandler {
    enum Decision { RESUME, SKIP }

    Decision decide(EmergencyAlert alert, List<Channel> affectedChannels);
}
