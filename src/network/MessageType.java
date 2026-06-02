// MessageType.java
package network;

import java.io.Serializable;
public enum MessageType implements Serializable {

    LOGIN,
    REGISTER,

    MOVE,
    CHAT,

    START_GAME,
    GAME_STATE,
    WIN,

    ERROR,
    DISCONNECT,
    LEAVE_GAME,

    GET_PLAYERS,
    JOIN_GAME,
    PHASE_CHANGE,

    // 🔥 NEW LOBBY / INVITES SYSTEM
    GAME_REQUEST,
    GAME_ACCEPT,
    GAME_REJECT

}