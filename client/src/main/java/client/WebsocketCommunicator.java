package client;

import com.google.gson.Gson;
import jakarta.websocket.ContainerProvider;
import jakarta.websocket.Endpoint;
import jakarta.websocket.Session;
import jakarta.websocket.WebSocketContainer;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorMessage;
import websocket.messages.NotificationMessage;
import websocket.messages.ServerMessage;

import jakarta.websocket.EndpointConfig;


import java.io.IOException;
import java.net.URI;


import websocket.messages.ErrorMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotificationMessage;

public class WebsocketCommunicator extends Endpoint {
    private final ServerMessageObserver observer;
    private final Gson gson;
    private Session session;
    private WebsocketCommunicator container;


    public WebsocketCommunicator(int port, ServerMessageObserver observer) throws ResponseException {
        this.observer = observer;
        this.gson = new Gson();
        this.container = ContainerProvider.getWebSocketContainer();
        this.session = container.connectToServer(this, uri);


        try {
            URI uri = URI.create("ws://localhost:" + port + "/ws");
            WebSocketContainer container = ContainerProvider.getWebSocketContainer();
            this.session = container.connectToServer(this, uri);
        } catch (Exception exception) {
            throw new ResponseException(500, "Error, unable to connect to the websocket server."
            );
        }


    }

    @Override
    public void onOpen(Session session, EndpointConfig endpointConfig) {
        this.session = session;
        session.addMessageHandler(String.class, this::onMessage);
    }

    private void onMessage(String json) {

        try {
            ServerMessage basicMessage = gson.fromJson(json, ServerMessage.class);


            if (basicMessage == null || basicMessage.getServerMessageType() == null) {
                throw new IllegalArgumentException("Invalid server message.");

            }


            ServerMessage specificMessage =
                    switch (basicMessage.getServerMessageType()) {
                        case LOAD_GAME -> gson.fromJson(json, LoadGameMessage.class);
                        case ERROR -> gson.fromJson(json, ErrorMessage.class);
                        case NOTIFICATION -> gson.fromJson(json, NotificationMessage.class);
                    };
            observer.notify(specificMessage);
        } catch (RuntimeException exception) {
            observer.notify(new ErrorMessage("Error: invalid server message")
            );
        }

    }


    public void send(UserGameCommand command) throws ResponseException {
        try {
            String json = gson.toJson(command);
            session.getBasicRemote().sendText(json);

        } catch (IOException | IllegalStateException exception) {
            throw new ResponseException(500, "Error: unable to send WebSocket command");
        }


    }
}