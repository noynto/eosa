package me.noynto.eosa.infrastructure.web;

import io.javalin.http.Context;
import io.javalin.http.Handler;
import me.noynto.eosa.application.ReadWorkshopActivityAmounts;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

/** Export CSV des montants d'activité d'un mois (paramètre {@code month=2026-12}), à reverser aux collaborateurs. */
public record GetWorkshopActivityAmountsCsvHandler(ReadWorkshopActivityAmounts readWorkshopActivityAmounts) implements Handler {

    @Override
    public void handle(Context ctx) {
        YearMonth month = null;
        String requested = ctx.queryParam("month");
        if (requested != null && !requested.isBlank()) {
            try {
                month = YearMonth.parse(requested.strip());
            } catch (DateTimeParseException e) {
                ctx.status(400).result("Mois invalide : attendu AAAA-MM.");
                return;
            }
        }
        var result = readWorkshopActivityAmounts.handle(new ReadWorkshopActivityAmounts.Command(month));
        StringBuilder csv = new StringBuilder("﻿Collaborateur;Activité;Date;Annulé;Montant par place (€);Places gardées;Encaissé (€);Remboursé (€);Net (€);Versé par Stripe (€)\n");
        int collected = 0;
        int refunded = 0;
        int paidOut = 0;
        for (var row : result.rows()) {
            csv.append(escape(row.venueName())).append(';').append(escape(row.activityName())).append(';').append(row.date()).append(';')
                    .append(row.sessionCancelled() ? "oui" : "non").append(';')
                    .append(euros(row.unitCents())).append(';').append(row.seats()).append(';')
                    .append(euros(row.collectedCents())).append(';').append(euros(row.refundedCents())).append(';')
                    .append(euros(row.netCents())).append(';').append(euros(row.paidOutCents())).append('\n');
            paidOut += row.paidOutCents();
            collected += row.collectedCents();
            refunded += row.refundedCents();
        }
        csv.append("Total;;;;;;").append(euros(collected)).append(';').append(euros(refunded)).append(';')
                .append(euros(collected - refunded)).append(';').append(euros(paidOut)).append('\n');
        ctx.contentType("text/csv; charset=utf-8");
        ctx.header("Content-Disposition", "attachment; filename=\"activites-" + result.month() + ".csv\"");
        ctx.result(csv.toString());
    }

    private static String euros(int cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString().replace('.', ',');
    }

    /** Un nom de lieu ne doit jamais ouvrir une formule dans un tableur : on neutralise le premier caractère. */
    private static String escape(String value) {
        String safe = value.replace("\"", "\"\"");
        if (!safe.isEmpty() && "=+-@\t\r".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        return "\"" + safe + "\"";
    }

}
