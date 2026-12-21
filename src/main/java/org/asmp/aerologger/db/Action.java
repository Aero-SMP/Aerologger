package org.asmp.aerologger.db;

/**
 * What a logged row did, stored as its fixed code
 * Grouped in tens so new actions slot in without renumbering, never reorder or reuse a code
 */
public enum Action {
    BREAK(0, "break"),
    PLACE(1, "place"),
    WATERLOG(2, "waterlog"),
    UNWATERLOG(3, "unwaterlog"),
    INTERACT(4, "interact"),
    SIGN_EDIT(5, "sign-edit"),
    PLUNGER(8, "plunger"),
    ITEM_ADD(10, "item-add"),
    ITEM_REMOVE(11, "item-remove"),
    ORDER(12, "order"),
    DROP(20, "drop"),
    PICKUP(21, "pickup"),
    CRAFT(22, "craft"),
    CONSUME(23, "consume"),
    THROW(24, "throw"),
    SHOOT(25, "shoot"),
    BOOK_EDIT(26, "book-edit"),
    BOOK_SIGN(27, "book-sign"),
    KILL(30, "kill"),
    EXPLODE(31, "explode"),
    DEATH(32, "death"),
    PLAYER_JOIN(40, "player-join"),
    PLAYER_LEAVE(41, "player-leave"),
    ADVANCEMENT(42, "advancement"),
    CHAT(50, "chat"),
    COMMAND(51, "command");

    public final int code;
    public final String id;

    Action(int code, String id) {
        this.code = code;
        this.id = id;
    }

    // join, leave and advancement (the 40s) are stored in their own player_events table
    public boolean isPlayerEvent() {
        return code / 10 == 4;
    }

    // chat and commands (the 50s) are stored in their own messages table
    public boolean isMessage() {
        return code / 10 == 5;
    }

    public static Action byCode(int code) {
        for (Action action : values()) {
            if (action.code == code) return action;
        }
        throw new IllegalArgumentException("Unknown action code " + code);
    }

    // null when nothing matches what was typed after action.
    public static Action byId(String id) {
        for (Action action : values()) {
            if (action.id.equals(id)) return action;
        }
        return null;
    }
}
