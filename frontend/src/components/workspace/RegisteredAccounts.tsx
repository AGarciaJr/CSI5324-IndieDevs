"use client";

import { useEffect, useState, type FormEvent } from "react";
import { apiRequest, errorMessage } from "../../lib/artistApi";

type Account = {
    id: number;
    username: string;
    displayName: string;
    role: "FAN" | "ARTIST" | "ADMIN";
    status: "ACTIVE" | "BANNED" | "SUSPENDED";
};

const PATH = "/api/moderation/accounts";

export function RegisteredAccounts({ accountId }: { accountId: number }) {
    const [accounts, setAccounts] = useState<Account[]>([]);
    const [selection, setSelection] = useState<Account | null>(null);
    const [query, setQuery] = useState("");
    const [busy, setBusy] = useState(true);
    const [error, setError] = useState("");
    const [notice, setNotice] = useState("");

    useEffect(() => {
        const request = new AbortController();
        apiRequest<Account[]>(accountId, PATH, { signal: request.signal })
            .then(setAccounts)
            .catch(err => { if (!request.signal.aborted) setError(errorMessage(err)); })
            .finally(() => { if (!request.signal.aborted) setBusy(false); });
        return () => request.abort();
    }, [accountId]);

    async function restore(event: FormEvent<HTMLFormElement>, target: Account) {
        event.preventDefault();
        const reason = String(new FormData(event.currentTarget).get("reason") ?? "").trim();
        if (!reason) {
            setError("Enter a reason for restoring access.");
            return;
        }
        setBusy(true);
        setError("");
        setNotice("");
        try {
            const updated = await apiRequest<Account>(accountId, `${PATH}/${target.id}/restore`, {
                method: "POST",
                body: JSON.stringify({ reason }),
            });
            setAccounts(previous => previous.map(account => account.id === updated.id ? updated : account));
            setSelection(null);
            setNotice(`Access restored for ${updated.username}.`);
        } catch (err) {
            setError(errorMessage(err));
        } finally {
            setBusy(false);
        }
    }

    const filtered = accounts.filter(account => [account.username, account.displayName, account.role, account.status]
        .some(value => value?.toLowerCase().includes(query.trim().toLowerCase())));

    return <section className="panel">
        <h2>Registered users</h2>
        <label>Filter by name, username, role, or status
            <input value={query} onChange={event => setQuery(event.target.value)} />
        </label>
        {error && <p role="alert">{error}</p>}
        {notice && <p role="status">{notice}</p>}
        {busy && <p role="status">Loading accounts…</p>}
        {!busy && !error && filtered.length === 0 && <p>No matching accounts.</p>}
        <div style={{ overflowX: "auto" }}>
            <table style={{ width: "100%", textAlign: "left" }}>
                <thead><tr><th scope="col">Name</th><th scope="col">Username</th><th scope="col">Role</th><th scope="col">Status</th><th scope="col">Action</th></tr></thead>
                <tbody>{filtered.map(account => <tr key={account.id}>
                    <td>{account.displayName}</td><td>{account.username}</td><td>{account.role}</td><td>{account.status}</td>
                    <td>{account.status !== "ACTIVE" && <button type="button" disabled={busy} onClick={() => {
                        setError("");
                        setNotice("");
                        setSelection(account);
                    }}>Restore access</button>}</td>
                </tr>)}</tbody>
            </table>
        </div>
        {selection && <form key={selection.id} className="community-form" onSubmit={event => restore(event, selection)}>
            <h3>Restore access for {selection.username}</h3>
            <label>Reason<textarea name="reason" maxLength={500} required /></label>
            <button className="primary" disabled={busy}>Confirm restoration</button>
            <button type="button" disabled={busy} onClick={() => setSelection(null)}>Cancel</button>
        </form>}
    </section>;
}
