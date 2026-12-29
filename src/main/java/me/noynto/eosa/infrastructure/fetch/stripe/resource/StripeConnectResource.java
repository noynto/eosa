package me.noynto.eosa.infrastructure.fetch.stripe.resource;

import com.google.gson.annotations.SerializedName;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeHttpClient;

import java.io.IOException;
import java.util.List;

/** Comptes connectés et transferts (Stripe Connect). */
public record StripeConnectResource(
        StripeHttpClient http
) {

    public AccountResponse retrieveAccount(String accountId) throws IOException, InterruptedException {
        return http.getOrThrow("/v1/accounts/" + StripeHttpClient.encode(accountId), AccountResponse.class);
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
            Capabilities capabilities,
            @SerializedName("payouts_enabled") boolean payoutsEnabled
    ) {
    }

    public record Capabilities(String transfers) {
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
