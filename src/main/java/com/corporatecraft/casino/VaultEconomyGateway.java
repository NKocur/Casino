package com.corporatecraft.casino;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;

final class VaultEconomyGateway {
    private final Object economy;
    private final Method balance;
    private final Method withdraw;
    private final Method deposit;
    private final Method transactionSuccess;

    private VaultEconomyGateway(Object economy, Class<?> economyType) throws ReflectiveOperationException {
        this.economy = economy;
        balance = economyType.getMethod("getBalance", OfflinePlayer.class);
        withdraw = economyType.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
        deposit = economyType.getMethod("depositPlayer", OfflinePlayer.class, double.class);
        transactionSuccess = withdraw.getReturnType().getMethod("transactionSuccess");
    }

    static VaultEconomyGateway discover(Server server) throws ReflectiveOperationException {
        Class<?> economyType = Class.forName("net.milkbowl.vault.economy.Economy");
        Object registration = server.getServicesManager().getRegistration(economyType);
        if (registration == null) throw new IllegalStateException("Vault has no registered economy provider");
        Object provider = registration.getClass().getMethod("getProvider").invoke(registration);
        if (provider == null) throw new IllegalStateException("Vault returned an empty economy provider");
        return new VaultEconomyGateway(provider, economyType);
    }

    double balance(OfflinePlayer player) throws ReflectiveOperationException {
        return ((Number) invoke(balance, player)).doubleValue();
    }

    Result withdraw(OfflinePlayer player, double amount) throws ReflectiveOperationException {
        return result(invoke(withdraw, player, amount));
    }

    Result deposit(OfflinePlayer player, double amount) throws ReflectiveOperationException {
        return result(invoke(deposit, player, amount));
    }

    private Result result(Object response) throws ReflectiveOperationException {
        boolean success = (boolean) transactionSuccess.invoke(response);
        String error = String.valueOf(response.getClass().getField("errorMessage").get(response));
        return new Result(success, error);
    }

    private Object invoke(Method method, Object... arguments) throws ReflectiveOperationException {
        try {
            return method.invoke(economy, arguments);
        } catch (InvocationTargetException exception) {
            if (exception.getCause() instanceof RuntimeException runtime) throw runtime;
            throw exception;
        }
    }

    record Result(boolean successful, String error) { }
}
