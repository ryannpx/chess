package client;

import com.google.gson.Gson;
import jakarta.websocket.Endpoint;
import websocket.messages.ServerMessage;

public class WebsocketCommunicator extends Endpoint {
    private final ServerMessageObserver observer;
    private final Gson gson;
    private Session session;


    public WebsocketCommunicator(int port, ServerMessageObserver observer) throws ResponseException {
        this.observer = observer;
        this.gson = new Gson();

    }
}
