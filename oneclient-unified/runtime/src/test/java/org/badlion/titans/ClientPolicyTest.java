package org.badlion.titans;

import com.google.gson.JsonParser;

public final class ClientPolicyTest {
    public static void main(String[] args) {
        ClientPolicy legacy = ClientPolicy.parse(new JsonParser().parse("{}").getAsJsonObject());
        check(legacy.module("esp", Rank.ADMIN)); check(legacy.module("esp", Rank.OWNER));
        check(!legacy.module("esp", Rank.USER)); check(!legacy.module("esp", Rank.SRMOD));
        check(!legacy.module("unknown", Rank.OWNER)); check(!legacy.feature("unknown"));
        ClientPolicy scoped = ClientPolicy.parse(new JsonParser().parse("{\"policy\":{\"permissions\":{\"esp\":false},\"features\":{\"sprays\":false}}}").getAsJsonObject());
        check(!scoped.module("esp", Rank.ADMIN)); check(scoped.module("chams", Rank.ADMIN));
        check(scoped.module("esp", Rank.OWNER)); check(!scoped.feature("sprays")); check(scoped.feature("clothCapes"));
        try {
            ClientPolicy.parse(new JsonParser().parse("{\"policy\":{\"permissions\":{\"esp\":\"true\"},\"features\":{}}}").getAsJsonObject());
            throw new AssertionError("String permission accepted");
        } catch (IllegalArgumentException expected) { }
        System.out.println("CLIENT_POLICY_PASS");
    }
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
}
