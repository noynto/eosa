package me.noynto.eosa.application;

import me.noynto.eosa.shared.WorkshopVenueId;
import me.noynto.eosa.workshop.WorkshopVenue;
import me.noynto.eosa.workshop.WorkshopVenueProvider;

import java.util.regex.Pattern;

public record UpdateStripeAccountOfWorkshopVenue(
        WorkshopVenueProvider workshopVenueProvider
) {

    private static final Pattern ACCOUNT_ID = Pattern.compile("acct_[A-Za-z0-9]+");

    public Result handle(Command command) {
        String accountId = command.stripeAccountId() == null || command.stripeAccountId().isBlank()
                ? null : command.stripeAccountId().strip();
        if (accountId != null && !ACCOUNT_ID.matcher(accountId).matches()) {
            throw new RuntimeException("L'identifiant d'un compte Stripe commence par « acct_ ».");
        }
        WorkshopVenue venue = workshopVenueProvider.read(command.workshopVenueId())
                .orElseThrow(() -> new RuntimeException("Ce lieu n'existe pas."));
        venue.setStripeAccountId(accountId);
        return new Result(workshopVenueProvider.write(venue));
    }

    public record Command(
            WorkshopVenueId workshopVenueId,
            String stripeAccountId
    ) {
    }

    public record Result(
            WorkshopVenue venue
    ) {
    }

}
