package network;

import java.io.Serializable;

/**
 * Generic network message exchanged between client and server.
 * Every message carries a {@link MessageType} that identifies its purpose
 * and an optional {@code data} payload (usually a String).
 * Implements Serializable so it can be sent over an ObjectOutputStream.
 */
public class Message implements Serializable {

    private MessageType type;
    private Object data;

    public Message(MessageType type, Object data) {
        this.type = type;
        this.data = data;
    }

    public MessageType getType() { return type; }
    public void setType(MessageType type) { this.type = type; }

    public Object getData() { return data; }
    public void setData(Object data) { this.data = data; }
}
