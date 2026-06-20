package network;

import java.io.Serializable;

/* Generic network message exchanged between client and server.
Carries a MessageType that identifies its purpose and an optional Object payload (usually a String).
Implements Serializable so it can be sent over an ObjectOutputStream/ObjectInputStream stream. */
public class Message implements Serializable {

    private MessageType type;
    private Object data;

    public Message(MessageType type, Object data) {
        this.type = type;
        this.data = data;
    }

    public MessageType getType() {
        return type;
    }


    public Object getData() {
        return data;
    }

}
