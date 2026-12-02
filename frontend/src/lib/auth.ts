export type Role = "Fan" | "Artist" | "Admin";

export interface UserPersona {
    id: number;
    artistId?: number;
    username: string;
    email: string;
    name: string;
    role: Role;
    avatar: string;
    description: string;
}

const API = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";

export function apiFetch(input: string, init?: RequestInit) {
    return fetch(input, { ...init, credentials: "include" });
}

export async function authRequest<T = UserPersona>(path: string, data?: object): Promise<T> {
    const response = await apiFetch(API + "/api/auth/" + path, data ? {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(data),
    } : undefined);
    if (!response.ok) {
        const problem = await response.json().catch(() => null);
        throw new Error(problem?.detail || (response.status === 400
            ? "Check the required fields and provide a password of at least eight characters."
            : "Unable to complete this account request."));
    }
    return response.status === 204 ? undefined as T : response.json();
}

export function registerAccount(data: {
    role: Role;
    name: string;
    email: string;
    password: string;
    genre?: string;
    location?: string;
    bio?: string;
    interests?: string;
    portfolioLinks?: string;
}) {
    return authRequest("register", { ...data, role: data.role.toUpperCase() });
}

export function getBackendAccountId(user: UserPersona): number {
    return user.id;
}

export function getActorHomePage(role: Role): string {
    return "/" + role.toLowerCase();
}
