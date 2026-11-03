///usr/bin/env jbang "$0" "$@" ; exit $?
//JAVA 11
//DEPS com.unblu.openapi:jersey3-client-v4:8.43.1
//SOURCES Util.java

/*
 * Lets a bot send a text message to a conversation, edits that message, reads it back
 * and ends the conversation again.
 *
 * Targets the findings of revapi/8.43.1_8.44.2, the same nine in both artifacts:
 *
 *   java.method.removed  EditMessageData::getText(), ::setText(..), ::text(..)
 *   java.method.removed  EditMessageData::getTextType(), ::setTextType(..), ::textType(..)
 *   java.method.removed  EditMessageData::getQuickReplies(), ::setQuickReplies(..),
 *                        ::quickReplies(..)
 *
 * EditMessageData is the polymorphic content of BotsApi.botsEditMessage. In 8.43.1 it has
 * a single subtype, TextEditMessageData, and the generator puts every property of that
 * subtype on the interface. In 8.44.2 a second subtype, AdaptiveCardEditMessageData,
 * appeared; the interface keeps only what the two have in common - type, fallbackText
 * and locale - and text, textType and quickReplies exist on TextEditMessageData only.
 * Code that holds the content in a variable of the interface type, as below, no longer
 * compiles. This example compiles against 8.43.1 and no longer compiles when the
 * dependency above is changed to 8.44.2.
 *
 * The JSON did not change: a TEXT edit is the same request in both versions, so this
 * program keeps running against a current server.
 *
 * Usage:
 *   ./EditBotTextMessage.java <server> --admin <username> --password <password>
 */

import java.util.Arrays;
import java.util.Collections;

import com.unblu.webapi.jersey.v4.V4ApiUtil;
import com.unblu.webapi.jersey.v4.api.BotsApi;
import com.unblu.webapi.jersey.v4.api.ConversationHistoryApi;
import com.unblu.webapi.jersey.v4.api.ConversationsApi;
import com.unblu.webapi.jersey.v4.api.PersonsApi;
import com.unblu.webapi.jersey.v4.invoker.ApiClient;
import com.unblu.webapi.model.v4.BotEditMessage;
import com.unblu.webapi.model.v4.BotPostMessage;
import com.unblu.webapi.model.v4.ConversationCreationData;
import com.unblu.webapi.model.v4.ConversationCreationParticipantData;
import com.unblu.webapi.model.v4.ConversationData;
import com.unblu.webapi.model.v4.ConversationHistoryMessageData;
import com.unblu.webapi.model.v4.ConversationsAddParticipantBody;
import com.unblu.webapi.model.v4.ConversationsEndBody;
import com.unblu.webapi.model.v4.EAuthorizationRole;
import com.unblu.webapi.model.v4.EConversationEndReason;
import com.unblu.webapi.model.v4.EConversationMessageTextType;
import com.unblu.webapi.model.v4.EConversationRealParticipationType;
import com.unblu.webapi.model.v4.EConversationVisibility;
import com.unblu.webapi.model.v4.EInitialEngagementType;
import com.unblu.webapi.model.v4.EPersonType;
import com.unblu.webapi.model.v4.EPostMessageType;
import com.unblu.webapi.model.v4.EditMessageData;
import com.unblu.webapi.model.v4.EditMessageResult;
import com.unblu.webapi.model.v4.PersonData;
import com.unblu.webapi.model.v4.SendMessageResult;
import com.unblu.webapi.model.v4.TextEditMessageData;
import com.unblu.webapi.model.v4.TextPostMessageData;

public class EditBotTextMessage {

    private static final String SCRIPT_NAME = "EditBotTextMessage.java";

    public static void main(String[] args) throws Exception {
        Util arguments = Util.parseAdminArgs(args, SCRIPT_NAME);

        ApiClient client = V4ApiUtil.getWithBasicAuth(arguments.getServerUrl(), arguments.getUsername(), arguments.getPassword());
        Util.applyRecommendedDeserialization(client.getJSON().getContext(null));
        PersonsApi personsApi = new PersonsApi(client);
        ConversationsApi conversationsApi = new ConversationsApi(client);
        BotsApi botsApi = new BotsApi(client);
        ConversationHistoryApi historyApi = new ConversationHistoryApi(client);

        PersonData visitor = personsApi.personsCreateOrUpdateVirtual(newPerson(EPersonType.VISITOR, EAuthorizationRole.WEBUSER), null);
        PersonData botPerson = personsApi.personsCreateOrUpdateBot(newPerson(EPersonType.BOT, EAuthorizationRole.REGISTERED_USER), null);
        System.out.println("Created visitor '" + visitor.getId() + "' and bot person '" + botPerson.getId() + "'");

        ConversationData conversation = conversationsApi.conversationsCreate(newConversation(visitor.getId()), null);
        System.out.println("Created conversation '" + conversation.getId() + "'");

        ConversationsAddParticipantBody addBot = new ConversationsAddParticipantBody();
        addBot.setPersonId(botPerson.getId());
        conversationsApi.conversationsAddParticipant(conversation.getId(), addBot, null);
        System.out.println("Added the bot person to the conversation");

        SendMessageResult sent = botsApi.botsSendMessage(newBotMessage(conversation.getId(), botPerson.getId()));
        System.out.println("Bot sent message '" + sent.getMessageId() + "'");

        // In 8.43.1 text, textType and quickReplies are declared on the EditMessageData
        // interface, so they can be set through a variable of that type.
        EditMessageData newContent = new TextEditMessageData();
        newContent.setType(EPostMessageType.TEXT);
        newContent.setText("Your appointment has moved to Wednesday at 10:00.");
        newContent.setTextType(EConversationMessageTextType.SIMPLE_TEXT);
        newContent.setQuickReplies(Collections.emptyList());

        BotEditMessage edit = new BotEditMessage();
        edit.setConversationId(conversation.getId());
        edit.setSenderPersonId(botPerson.getId());
        edit.setMessageId(sent.getMessageId());
        edit.setEditMessageData(newContent);

        EditMessageResult edited = botsApi.botsEditMessage(edit);
        System.out.println("Edited message '" + edited.getMessageId() + "' to '" + edit.getEditMessageData().getText() + "'");

        ConversationHistoryMessageData read = historyApi.conversationHistoryGetMessage(conversation.getId(), sent.getMessageId());
        System.out.println("Read back '" + read.getText() + "', last edited by '" + read.getLastEditedByPersonId() + "'");

        ConversationsEndBody endBody = new ConversationsEndBody();
        endBody.setReason(EConversationEndReason.ENDED_BY_PARTICIPANT);
        conversationsApi.conversationsEnd(conversation.getId(), endBody, null);
        System.out.println("Ended conversation '" + conversation.getId() + "'");
    }

    private static BotPostMessage newBotMessage(String conversationId, String botPersonId) {
        TextPostMessageData text = new TextPostMessageData();
        text.set$Type(TextPostMessageData.TypeEnum.TEXTPOSTMESSAGEDATA);
        text.setType(EPostMessageType.TEXT);
        text.setText("Your appointment is on Tuesday at 10:00.");
        text.setTextType(EConversationMessageTextType.SIMPLE_TEXT);

        BotPostMessage message = new BotPostMessage();
        message.set$Type(BotPostMessage.TypeEnum.BOTPOSTMESSAGE);
        message.setConversationId(conversationId);
        message.setSenderPersonId(botPersonId);
        message.setMessageData(text);
        return message;
    }

    private static ConversationCreationData newConversation(String visitorId) {
        ConversationCreationParticipantData contextPerson = new ConversationCreationParticipantData();
        contextPerson.set$Type(ConversationCreationParticipantData.TypeEnum.CONVERSATIONCREATIONPARTICIPANTDATA);
        contextPerson.setPersonId(visitorId);
        contextPerson.setParticipationType(EConversationRealParticipationType.CONTEXT_PERSON);

        ConversationCreationData conversation = new ConversationCreationData();
        conversation.set$Type(ConversationCreationData.TypeEnum.CONVERSATIONCREATIONDATA);
        conversation.setTopic("Appointment of the Example Company");
        conversation.setInitialEngagementType(EInitialEngagementType.CHAT_REQUEST);
        conversation.setConversationVisibility(EConversationVisibility.PRIVATE);
        conversation.setSourceId("example-conversation-" + Util.randomSuffix());
        conversation.setParticipants(Arrays.asList(contextPerson));
        return conversation;
    }

    private static PersonData newPerson(EPersonType personType, EAuthorizationRole role) {
        String unique = Util.randomSuffix();
        PersonData person = new PersonData();
        person.set$Type(PersonData.TypeEnum.PERSONDATA);
        person.setPersonType(personType);
        person.setAuthorizationRole(role);
        person.setSourceId("example-" + personType.getValue().toLowerCase() + "-" + unique);
        person.setUsername("example-" + personType.getValue().toLowerCase() + "-" + unique);
        person.setEmail("person+" + unique + "@example.com");
        return person;
    }
}
