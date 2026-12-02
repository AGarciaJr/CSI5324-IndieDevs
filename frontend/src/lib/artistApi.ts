import { apiFetch } from "./auth";
import { ArtistPost } from "../types/artist";

export const API_BASE = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";

/** Calls the backend as the signed-in account and throws the server's own message when it refuses. */
export async function apiRequest<T>(accountId: number, path: string, options: RequestInit = {}): Promise<T> {
    const headers: Record<string, string> = {};
    if (accountId > 0) headers["X-User-Id"] = String(accountId);
    if (options.body) headers["Content-Type"] = "application/json";

    let res: Response;
    try {
        res = await apiFetch(`${API_BASE}${path}`, { ...options, headers });
    } catch (err) {
        if (err instanceof DOMException && err.name === "AbortError") throw err;
        throw new Error("Could not reach the server. Your changes have not been saved. Please try again.");
    }
    if (!res.ok) {
        const problem = await res.json().catch(() => null);
        throw new Error(problem?.detail || `Request failed (${res.status}). Please try again.`);
    }
    const text = await res.text();
    return (text ? JSON.parse(text) : undefined) as T;
}

export function errorMessage(err: unknown): string {
    return err instanceof Error ? err.message : String(err);
}

export type PostComment = {
    id: number;
    authorId?: number;
    authorName: string;
    authorRole?: "Fan" | "Artist";
    content: string;
    createdAt?: string;
    hidden: boolean;
};

export type BlockedUser = { id: number; blockedUserId: number; blockedUserName: string; reason?: string };

type PostView = {
    id: number;
    artistId?: number;
    authorName: string;
    text: string;
    isPublic: boolean;
    commentsAllowed: boolean;
    createdAt?: string;
    files: { name?: string; type?: string; content: string }[];
};

export async function fetchArtistPosts(accountId: number, artistId: number, signal?: AbortSignal): Promise<ArtistPost[]> {
    const feed = await apiRequest<PostView[]>(accountId, `/api/posts/artist/${artistId}`, { signal });
    return feed.map((p) => ({
        id: String(p.id),
        artistId: p.artistId,
        authorName: p.authorName,
        text: p.text || "",
        public: p.isPublic,
        comments: p.commentsAllowed,
        createdAt: p.createdAt,
        files: p.files.map((f) => ({ name: f.name || "", type: f.type || "", data: f.content })),
    }));
}
