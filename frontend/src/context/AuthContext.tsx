"use client";

import React, { createContext, useContext, useState, useCallback, useEffect } from "react";
import { authRequest, type Role, type UserPersona } from "../lib/auth";

interface AuthContextType {
    currentUser: UserPersona | null;
    isAuthenticated: boolean;
    isInitialized: boolean;
    login: (username: string, password?: string, requiredRole?: Role) => Promise<{ success: boolean; error?: string }>;
    logout: () => void;
    hasRole: (role: Role) => boolean;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export function AuthProvider({ children }: { children: React.ReactNode }) {
    const [currentUser, setCurrentUser] = useState<UserPersona | null>(null);
    const [isInitialized, setIsInitialized] = useState(false);

    useEffect(() => {
        let active = true;
        authRequest("me").then(user => {
            if (active) setCurrentUser(user);
        }).catch(() => {}).finally(() => {
            if (active) setIsInitialized(true);
        });
        return () => { active = false; };
    }, []);

    const login = useCallback(async (username: string, password?: string, role?: Role) => {
        if (!password || !role) return { success: false, error: "Enter your password and select your account type." };
        try {
            setCurrentUser(await authRequest("login", { username, password, role: role.toUpperCase() }));
            return { success: true };
        } catch (error) {
            return { success: false, error: error instanceof Error ? error.message : "Authentication failed." };
        }
    }, []);

    const logout = useCallback(() => {
        void authRequest<void>("logout", {}).then(() => setCurrentUser(null)).catch((error) => {
            window.alert(error instanceof Error ? error.message : "Sign out failed.");
        });
    }, []);

    return (
        <AuthContext.Provider value={{
            currentUser,
            isAuthenticated: !!currentUser,
            isInitialized,
            login,
            logout,
            hasRole: (role) => currentUser?.role === role,
        }}>
            {children}
        </AuthContext.Provider>
    );
}

export function useAuth() {
    const context = useContext(AuthContext);
    if (!context) throw new Error("useAuth must be used within an AuthProvider");
    return context;
}
