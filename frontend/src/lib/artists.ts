import type { Artist } from "../types/artist";

export async function fetchArtistById(id: number | string): Promise<Artist | null> {
    const apiBase = process.env.NEXT_PUBLIC_API_URL || "http://localhost:8080";
    try {
        const response = await fetch(`${apiBase}/api/artists/${id}`, {
            signal: AbortSignal.timeout(5000),
        });
        return response.ok ? response.json() : null;
    } catch {
        return null;
    }
}
