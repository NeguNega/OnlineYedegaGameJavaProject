package network;

import java.io.Serializable;

/**
 * All message types that can be sent between client and server.
 *
 * Auth:        LOGIN, REGISTER
 * Matchmaking: JOIN_GAME, START_GAME, LEAVE_GAME
 * Gameplay:    MOVE, GAME_STATE, PHASE_CHANGE, WIN
 * Invites:     GAME_REQUEST, GAME_ACCEPT, GAME_REJECT
 * Lobby:       GET_PLAYERS
 * General:     ERROR, DISCONNECT
 *
 * Note: CHAT is reserved for a future chat feature and is not yet implemented.
 */
public enum MessageType implements Serializable {

    // --- Auth ---
    LOGIN,
    REGISTER,

    // --- Gameplay ---
    MOVE,
    START_GAME,
    GAME_STATE,
    PHASE_CHANGE,
    WIN,

    // --- Matchmaking ---
    JOIN_GAME,
    LEAVE_GAME,

    // --- Lobby ---
    GET_PLAYERS,

    // --- Invites ---
    GAME_REQUEST,
    GAME_ACCEPT,
    GAME_REJECT,

    // --- General ---
    ERROR,
    DISCONNECT,

    // --- Reserved (not yet implemented) ---
    CHAT
}
