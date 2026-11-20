///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 11
//DEPS com.unblu.openapi:jersey3-client-v4:8.44.2
//SOURCES Util.java

/*
 * Creates a dialog bot that lets the visitor type while it is thinking, reads it back
 * and deletes it again. Prepares the matching thinking-indicator parameters on the way.
 *
 * Targets the findings of revapi/8.44.2_8.45.2/models-v4:
 *
 *   java.class.removed               enum EThinkingInputMode
 *   java.method.returnTypeChanged    DialogBotData::getThinkingInputMode(), and the same on
 *                                    AriaDialogBotData, CopilotDialogBotData,
 *                                    CustomDialogBotData and ThinkingIndicatorParams
 *   java.method.parameterTypeChanged ::setThinkingInputMode(..), ::thinkingInputMode(..)
 *                                    on the same five types
 *
 * and the six DialogBotData / ThinkingIndicatorParams findings repeated in
 * revapi/8.44.2_8.45.2/jersey3-client-v4.
 *
 * EThinkingInputMode was renamed to EBotTurnInputMode in 8.45.2 and the old name
 * removed. The properties kept their name, thinkingInputMode, only their type changed.
 * This example compiles against 8.44.2 and no longer compiles when the dependency above
 * is changed to 8.45.2.
 *
 * The constants are unchanged (ALLOW_STOP, ALLOW_SEND, ALLOW_TYPE) and so is the JSON, so
 * this program keeps running against a current server even though it no longer compiles
 * against a current client.
 *
 * Usage:
 *   ./CreateBotWithThinkingInputMode.java <server> --admin <username> --password <password>
 */

import com.unblu.webapi.jersey.v4.V4ApiUtil;
import com.unblu.webapi.jersey.v4.api.BotsApi;
import com.unblu.webapi.jersey.v4.api.PersonsApi;
import com.unblu.webapi.jersey.v4.invoker.ApiClient;
import com.unblu.webapi.model.v4.CustomDialogBotData;
import com.unblu.webapi.model.v4.DialogBotData;
import com.unblu.webapi.model.v4.EAuthorizationRole;
import com.unblu.webapi.model.v4.EBotDialogFilter;
import com.unblu.webapi.model.v4.EBotDialogTimeoutBehavior;
import com.unblu.webapi.model.v4.EPersonType;
import com.unblu.webapi.model.v4.ERegistrationStatus;
import com.unblu.webapi.model.v4.EThinkingInputMode;
import com.unblu.webapi.model.v4.EWebApiVersion;
import com.unblu.webapi.model.v4.PersonData;
import com.unblu.webapi.model.v4.ThinkingIndicatorParams;

public class CreateBotWithThinkingInputMode {

    private static final String SCRIPT_NAME = "CreateBotWithThinkingInputMode.java";

    public static void main(String[] args) throws Exception {
        Util arguments = Util.parseAdminArgs(args, SCRIPT_NAME);

        ApiClient client = V4ApiUtil.getWithBasicAuth(arguments.getServerUrl(), arguments.getUsername(), arguments.getPassword());
        Util.applyRecommendedDeserialization(client.getJSON().getContext(null));
        PersonsApi personsApi = new PersonsApi(client);
        BotsApi botsApi = new BotsApi(client);

        PersonData botPerson = createBotPerson(personsApi);
        System.out.println("Created bot person '" + botPerson.getUsername() + "' with id '" + botPerson.getId() + "'");

        // In 8.44.2 the type of thinkingInputMode is EThinkingInputMode.
        CustomDialogBotData bot = newBot(botPerson.getId());
        bot.setThinkingInputMode(EThinkingInputMode.ALLOW_TYPE);

        DialogBotData createdBot = botsApi.botsCreate(bot, null);
        System.out.println("Created bot '" + createdBot.getName() + "' with id '" + createdBot.getId() + "'");

        DialogBotData readBot = botsApi.botsRead(createdBot.getId(), null);
        EThinkingInputMode mode = readBot.getThinkingInputMode();
        System.out.println("Read bot '" + readBot.getName() + "', thinking input mode: " + mode);

        // The same enum types the per-call override of the thinking indicator. Sending it
        // needs the token of a running bot dialog, so it is only built here.
        ThinkingIndicatorParams params = new ThinkingIndicatorParams()
                .thinkingText("Checking the opening hours...")
                .thinkingInputMode(EThinkingInputMode.ALLOW_STOP);
        System.out.println("Thinking indicator parameters: input mode " + params.getThinkingInputMode());

        botsApi.botsDelete(createdBot.getId());
        System.out.println("Deleted bot '" + createdBot.getId() + "'");
    }

    private static CustomDialogBotData newBot(String botPersonId) {
        CustomDialogBotData bot = new CustomDialogBotData();
        bot.setName("example-bot-" + Util.randomSuffix());
        bot.setDescription("Dialog bot of the Example Company");
        bot.setBotPersonId(botPersonId);
        bot.setWebhookEndpoint("https://bot.example.com/webhook");
        bot.setWebhookStatus(ERegistrationStatus.INACTIVE);
        bot.setWebhookApiVersion(EWebApiVersion.V4);
        bot.setOutboundTimeoutMillis(3000L);
        bot.setOnboardingFilter(EBotDialogFilter.NONE);
        bot.setOnboardingOrder(10);
        bot.setOffboardingFilter(EBotDialogFilter.NONE);
        bot.setOffboardingOrder(10);
        bot.setReboardingEnabled(false);
        bot.setReboardingOrder(10);
        bot.setNeedsCounterpartPresence(false);
        bot.setOnTimeoutBehavior(EBotDialogTimeoutBehavior.HAND_OFF);
        return bot;
    }

    private static PersonData createBotPerson(PersonsApi personsApi) throws Exception {
        PersonData botPerson = new PersonData();
        botPerson.set$Type(PersonData.TypeEnum.PERSONDATA);
        botPerson.setPersonType(EPersonType.BOT);
        botPerson.setAuthorizationRole(EAuthorizationRole.REGISTERED_USER);
        botPerson.setSourceId("example-bot-person-" + Util.randomSuffix());
        botPerson.setUsername("example-bot-person-" + Util.randomSuffix());
        botPerson.setEmail("bot@example.com");
        return personsApi.personsCreateOrUpdateBot(botPerson, null);
    }
}
