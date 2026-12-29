package me.noynto.eosa.application;

import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;

import java.util.Optional;

public record ReadStripeAccountOfWorkshopVenue(
        WorkshopVenueProvider workshopVenueProvider,
        ConnectedAccountProvider connectedAccountProvider
) {

    public Result handle(Command command) {
        WorkshopVenue venue = workshopVenueProvider.read(command.workshopVenueId())
                .orElseThrow(() -> new RuntimeException("Ce lieu n'existe pas."));
        if (venue.getStripeAccountId() == null) {
            return new Result(false, Optional.empty());
        }
        return new Result(true, connectedAccountProvider.read(venue.getStripeAccountId()));
    }

    public record Command(
            WorkshopVenueId workshopVenueId
    ) {
    }

    /** @param account vide si aucun compte n'est saisi, ou si Stripe ne le reconnaît pas */
    public record Result(
            boolean filled,
            Optional<ConnectedAccount> account
    ) {
    }

}
