package me.noynto.eosa.infrastructure.fetch.stripe.resource;

import com.google.gson.annotations.SerializedName;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeHttpClient;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Comptes connectés et transferts (Stripe Connect). */
public record StripeConnectResource(
        StripeHttpClient http
) {

    public AccountResponse retrieveAccount(String accountId) throws IOException, InterruptedException {
        return http.getOrThrow("/v1/accounts/" + StripeHttpClient.encode(accountId), AccountResponse.class);
    }

    /**
     * Compte qui ne fait que recevoir des transferts : tableau de bord Express, vérifications menées par Stripe, frais
     * et pertes à la charge d'EOSA. La création passe par l'API v2, la lecture et les transferts par la v1.
     */
    public AccountResponse createAccount(String name, String email, String idempotencyKey)
            throws IOException, InterruptedException {
        Map<String, Object> body = Map.of(
                "display_name", name,
                "contact_email", email,
                "dashboard", "express",
                "identity", Map.of("country", "FR"),
                "configuration", Map.of("recipient", Map.of("capabilities",
                        Map.of("stripe_balance", Map.of("stripe_transfers", Map.of("requested", true))))),
                "defaults", Map.of("responsibilities",
                        Map.of("fees_collector", "application", "losses_collector", "application")));
        AccountResponse account = http.postV2("/v2/core/accounts", body, idempotencyKey, AccountResponse.class);
        if (account == null || account.id() == null) {
            throw new IOException("Stripe n'a pas créé le compte.");
        }
        return account;
    }

    public AccountLinkResponse createAccountLink(String accountId, String returnUrl)
            throws IOException, InterruptedException {
        Map<String, Object> body = Map.of(
                "account", accountId,
                "use_case", Map.of(
                        "type", "account_onboarding",
                        "account_onboarding", Map.of(
                                "return_url", returnUrl,
                                "refresh_url", returnUrl)));
        AccountLinkResponse link = http.postV2("/v2/core/account_links", body,
                java.util.UUID.randomUUID().toString(), AccountLinkResponse.class);
        if (link == null || link.url() == null) {
            throw new IOException("Stripe n'a pas créé le lien d'inscription.");
        }
        return link;
    }

    public record AccountLinkResponse(String url) {
    }

    public TransferList listTransfers(String transferGroup) throws IOException, InterruptedException {
        return http.getOrThrow("/v1/transfers?limit=100&transfer_group=" + StripeHttpClient.encode(transferGroup),
                TransferList.class);
    }

    public TransferResponse retrieveTransfer(String transferId) throws IOException, InterruptedException {
        return http.getOrThrow("/v1/transfers/" + StripeHttpClient.encode(transferId), TransferResponse.class);
    }

    public TransferResponse createTransfer(String accountId, long amountCents, String transferGroup,
                                           String idempotencyKey) throws IOException, InterruptedException {
        TransferResponse transfer = http.postIdempotent("/v1/transfers",
                "amount=" + amountCents + "&currency=eur&destination=" + StripeHttpClient.encode(accountId)
                        + "&transfer_group=" + StripeHttpClient.encode(transferGroup),
                idempotencyKey, TransferResponse.class);
        if (transfer == null || transfer.id() == null) {
            throw new IOException("Stripe n'a pas créé le transfert.");
        }
        return transfer;
    }

    public record AccountResponse(
            String id,
            String email,
            Capabilities capabilities,
            @SerializedName("payouts_enabled") boolean payoutsEnabled,
            Requirements requirements
    ) {
    }

    public record Capabilities(String transfers) {
    }

    public record Requirements(@SerializedName("currently_due") List<String> currentlyDue) {
    }

    public record TransferList(List<TransferResponse> data) {
    }

    public record TransferResponse(
            String id,
            String destination,
            int amount,
            @SerializedName("transfer_group") String transferGroup,
            boolean reversed
    ) {
    }

}
