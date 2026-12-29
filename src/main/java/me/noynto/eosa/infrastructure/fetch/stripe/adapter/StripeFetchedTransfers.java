package me.noynto.eosa.infrastructure.fetch.stripe.adapter;

import me.noynto.eosa.checkout.Transfer;
import me.noynto.eosa.checkout.TransferProvider;
import me.noynto.eosa.checkout.TransferRefusedException;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeRefusedException;
import me.noynto.eosa.infrastructure.fetch.stripe.resource.StripeConnectResource;

import java.util.Optional;
import java.util.stream.Stream;

public record StripeFetchedTransfers(
        StripeConnectResource connectResource
) implements TransferProvider {

    @Override
    public Stream<String> readIds(String group) {
        try {
            return connectResource.listTransfers(group).data().stream()
                    .filter(transfer -> !transfer.reversed())
                    .map(StripeConnectResource.TransferResponse::id);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Impossible de lire les transferts chez Stripe.", e);
        }
    }

    @Override
    public Optional<Transfer> read(String transferId) {
        try {
            var transfer = connectResource.retrieveTransfer(transferId);
            return Optional.of(new Transfer(transfer.id(), transfer.destination(), transfer.amount(),
                    transfer.transferGroup(), null));
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Impossible de lire le transfert chez Stripe.", e);
        }
    }

    @Override
    public Transfer write(Transfer transfer) {
        try {
            var response = connectResource.createTransfer(transfer.accountId(), transfer.amountCents(),
                    transfer.group(), transfer.idempotencyKey());
            return new Transfer(response.id(), transfer.accountId(), transfer.amountCents(), transfer.group(),
                    transfer.idempotencyKey());
        } catch (StripeRefusedException e) {
            String message = e.getMessage().contains("balance_insufficient")
                    ? "Le solde disponible du compte Stripe d'EOSA ne suffit pas. Réessayez quand les paiements seront disponibles."
                    : "Stripe a refusé le transfert : " + e.stripeMessage();
            // 409 : la même demande est en cours ; 429 et 5xx : rien ne dit ce que Stripe a fait.
            boolean refused = e.statusCode() >= 400 && e.statusCode() < 500
                    && e.statusCode() != 409 && e.statusCode() != 429;
            throw refused ? new TransferRefusedException(message, e) : new RuntimeException(message, e);
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Stripe ne répond pas. Réessayez : le versement ne sera pas fait deux fois.", e);
        }
    }

}
