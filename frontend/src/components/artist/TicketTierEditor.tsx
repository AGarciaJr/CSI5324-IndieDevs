"use client";

import React from "react";
import { TicketTier } from "../../types/artist";

export function TicketTierEditor({ tiers, onChange, error }: {
    tiers: TicketTier[];
    onChange: (tiers: TicketTier[]) => void;
    error?: string;
}) {
    function update(index: number, change: Partial<TicketTier>) {
        onChange(tiers.map((tier, i) => (i === index ? { ...tier, ...change } : tier)));
    }

    return (
        <fieldset style={{ margin: "14px 0", border: "1px solid var(--line-strong)", borderRadius: "12px", padding: "14px" }}>
            <legend style={{ fontSize: "12px", fontWeight: 700 }}>Ticket tiers</legend>
            {tiers.map((tier, i) => (
                <div key={i} style={{ display: "flex", gap: "8px", alignItems: "center", marginBottom: "8px" }}>
                    <input
                        aria-label={`Tier ${i + 1} name`}
                        placeholder="General admission"
                        value={tier.name}
                        onChange={(e) => update(i, { name: e.target.value })}
                        style={{ flex: 2, margin: 0 }}
                    />
                    <input
                        aria-label={`Tier ${i + 1} price`}
                        type="number"
                        min={0}
                        step="0.01"
                        placeholder="Price ($)"
                        value={tier.price}
                        onChange={(e) => update(i, { price: e.target.value })}
                        style={{ flex: 1, margin: 0 }}
                    />
                    {tiers.length > 1 && (
                        <button type="button" className="btn-secondary" onClick={() => onChange(tiers.filter((_, j) => j !== i))}>
                            Remove
                        </button>
                    )}
                </div>
            ))}
            {error && <small className="field-error">{error}</small>}
            <button type="button" className="btn-secondary" onClick={() => onChange([...tiers, { name: "", price: "" }])}>
                + Add tier
            </button>
        </fieldset>
    );
}
