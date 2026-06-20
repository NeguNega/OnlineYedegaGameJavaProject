package network;

import java.io.Serializable;

/* All message types used by the client-server protocol.
Each constant identifies the purpose of a Message so both sides know how to handle the payload.
Implements Serializable because MessageType is carried inside the serialized Message object. */
public enum MessageType implements Serializable {

    //  Authunticaion
    LOGIN,
    REGISTER,

    //  Gameplay
    MOVE,
    START_GAME,
    GAME_STATE,
    PHASE_CHANGE,
    WIN,

    // Matchmaking
    JOIN_GAME,
    LEAVE_GAME,

    // Lobby
    GET_PLAYERS,

    // Invites
    GAME_REQUEST,
    GAME_ACCEPT,
    GAME_REJECT,

    // General
    ERROR,
    DISCONNECT,

}
