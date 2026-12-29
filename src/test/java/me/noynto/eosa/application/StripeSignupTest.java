package me.noynto.eosa.application;

import me.noynto.eosa.checkout.AccountSignupLink;
import me.noynto.eosa.checkout.ConnectedAccount;
import me.noynto.eosa.checkout.ConnectedAccountProvider;
import me.noynto.eosa.event.Collaborator;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.InvalidSignupLinkException;
import me.noynto.eosa.shared.CollaboratorId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StripeSignupTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2027-01-01T10:00:00Z"), ZoneOffset.UTC);
    private final CollaboratorId id = new CollaboratorId("collaborator");
    private final Collaborator collaborator = new Collaborator();
    private final CollaboratorProvider collaborators = mock(CollaboratorProvider.class);
    private final ConnectedAccountProvider accounts = mock(ConnectedAccountProvider.class);

    @BeforeEach
    void setUp() {
        collaborator.setId(id);
        collaborator.setName("Studio");
        collaborator.setContactEmail("studio@example.com");
        when(collaborators.read(id)).thenReturn(Optional.of(collaborator));
        when(collaborators.write(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(accounts.write(any())).thenReturn(new ConnectedAccount("acct_new", null, null, false, false, true, null));
    }

    @Test
    void invite_createsOneAccountAndKeepsTheSameLink() {
        invite();
        String token = collaborator.getStripeSignupToken();
        invite();

        assertEquals("acct_new", collaborator.getStripeAccountId());
        assertNotNull(token);
        assertEquals(token, collaborator.getStripeSignupToken());
        verify(accounts, times(1)).write(any());
    }

    @Test
    void invite_keepsAnExistingAccount() {
        collaborator.setStripeAccountId("acct_old");

        invite();

        assertEquals("acct_old", collaborator.getStripeAccountId());
        verify(accounts, never()).write(any());
    }

    @Test
    void start_opensStripeOnlyWhileSomethingIsMissing() {
        collaborator.setStripeAccountId("acct_old");
        collaborator.setStripeSignupToken("token");
        collaborator.setStripeSignupExpiresAt(CLOCK.instant().plusSeconds(60));
        when(collaborators.readIds("token")).thenAnswer(invocation -> Stream.of(id));
        when(accounts.read("acct_old")).thenReturn(Optional.of(
                new ConnectedAccount("acct_old", null, null, false, false, true, null)));
        var start = new StartStripeSignup(collaborators, accounts,
                link -> new AccountSignupLink(link.accountId(), link.returnUrl(), "https://stripe.test/signup"), CLOCK);

        assertEquals("https://stripe.test/signup",
                start.handle(new StartStripeSignup.Command("token", "https://eosa.me/back")).url());

        when(accounts.read("acct_old")).thenReturn(Optional.of(
                new ConnectedAccount("acct_old", null, null, true, true, false, null)));
        assertThrows(RuntimeException.class,
                () -> start.handle(new StartStripeSignup.Command("token", "https://eosa.me/back")));
    }

    @Test
    void changingTheAccountRevokesTheLink() {
        collaborator.setStripeAccountId("acct_old");
        collaborator.setStripeSignupToken("token");
        var update = new UpdateStripeAccountOfCollaborator(collaborators);

        update.handle(new UpdateStripeAccountOfCollaborator.Command(id, "acct_old"));
        assertEquals("token", collaborator.getStripeSignupToken());

        update.handle(new UpdateStripeAccountOfCollaborator.Command(id, "acct_other"));
        assertNull(collaborator.getStripeSignupToken());
    }

    @Test
    void anExpiredLinkIsRefusedAndReplaced() {
        collaborator.setStripeAccountId("acct_old");
        collaborator.setStripeSignupToken("token");
        collaborator.setStripeSignupExpiresAt(CLOCK.instant());
        when(collaborators.readIds("token")).thenAnswer(invocation -> Stream.of(id));

        assertThrows(InvalidSignupLinkException.class, () -> new ReadStripeSignup(collaborators, accounts, CLOCK)
                .handle(new ReadStripeSignup.Command("token")));

        invite();
        assertNotEquals("token", collaborator.getStripeSignupToken());
    }

    private void invite() {
        new InviteCollaboratorToStripe(collaborators, accounts, CLOCK)
                .handle(new InviteCollaboratorToStripe.Command(id, false));
    }

}
