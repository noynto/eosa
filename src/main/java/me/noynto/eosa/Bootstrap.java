package me.noynto.eosa;

import com.github.mustachejava.DefaultMustacheFactory;
import io.javalin.Javalin;
import io.javalin.rendering.FileRenderer;
import me.noynto.eosa.pagevideo.PageVideoProvider;
import me.noynto.eosa.service.BusinessTime;
import io.javalin.rendering.template.JavalinMustache;
import java.time.Clock;
import java.time.Duration;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import me.noynto.eosa.application.*;
import me.noynto.eosa.cart.CartProvider;
import me.noynto.eosa.cart.CartShippingRuleProvider;
import me.noynto.eosa.charm.CharmProvider;
import me.noynto.eosa.collection.CollectionProvider;
import me.noynto.eosa.video.VideoProvider;
import me.noynto.eosa.hash.CryptProvider;
import me.noynto.eosa.identity.IdentityProvider;
import me.noynto.eosa.identity.IdentitySessionProvider;
import me.noynto.eosa.image.ImageProvider;
import me.noynto.eosa.infrastructure.fetch.mondialrelay.adapter.MondialRelayFetchedShippingLabels;
import me.noynto.eosa.infrastructure.fetch.mondialrelay.config.MondialRelayConnectConfiguration;
import me.noynto.eosa.infrastructure.fetch.mondialrelay.config.MondialRelayConnectProperties;
import me.noynto.eosa.infrastructure.fetch.mondialrelay.config.MondialRelayTrackingProperties;
import me.noynto.eosa.infrastructure.fetch.mondialrelay.resource.MondialRelayShipmentResource;
import me.noynto.eosa.infrastructure.fetch.mondialrelay.resource.MondialRelayTrackingResource;
import me.noynto.eosa.shipping.ShippingLabelProvider;
import me.noynto.eosa.infrastructure.fetch.stripe.adapter.StripeFetchedAccountSignupLinks;
import me.noynto.eosa.infrastructure.fetch.stripe.adapter.StripeFetchedCheckouts;
import me.noynto.eosa.infrastructure.fetch.stripe.adapter.StripeFetchedConnectedAccounts;
import me.noynto.eosa.infrastructure.fetch.stripe.adapter.StripeFetchedTransfers;
import me.noynto.eosa.infrastructure.fetch.stripe.resource.StripeConnectResource;
import me.noynto.eosa.infrastructure.fetch.stripe.adapter.StripeFetchedRefunds;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeConfiguration;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeHttpClient;
import me.noynto.eosa.infrastructure.fetch.stripe.config.StripeProperties;
import me.noynto.eosa.infrastructure.fetch.stripe.resource.StripeCheckoutSessionResource;
import me.noynto.eosa.infrastructure.persistence.*;
import me.noynto.eosa.infrastructure.persistence.jdbc.JdbcConfiguration;
import me.noynto.eosa.infrastructure.security.SecuredCrypts;
import me.noynto.eosa.infrastructure.web.*;
import me.noynto.eosa.jewel.JewelCategory;
import me.noynto.eosa.jewel.JewelProvider;
import me.noynto.eosa.metal.MetalColorProvider;
import me.noynto.eosa.order.OrderProvider;
import me.noynto.eosa.infrastructure.mail.MailTemplates;
import me.noynto.eosa.infrastructure.mail.SmtpSentMails;
import me.noynto.eosa.infrastructure.mail.config.SmtpConfiguration;
import me.noynto.eosa.mail.MailProvider;
import me.noynto.eosa.task.AnnounceEventBookingOpeningsTask;
import me.noynto.eosa.task.CreateDefaultAdministratorIdentityTask;
import me.noynto.eosa.task.ExpirePendingEventBookingsTask;
import me.noynto.eosa.task.PurgeEventPersonalDataTask;
import me.noynto.eosa.task.RetryEventEmailsTask;
import me.noynto.eosa.task.SendTestEmailTask;
import me.noynto.eosa.task.PurgeOrderPersonalDataTask;
import me.noynto.eosa.task.SettleGiftCardsTask;
import me.noynto.eosa.task.SettleOrdersTask;
import me.noynto.eosa.task.TrackOrderShipmentsTask;
import me.noynto.eosa.task.SendEventRemindersTask;
import me.noynto.eosa.event.EventBookingProvider;
import me.noynto.eosa.event.Event;
import me.noynto.eosa.event.EventProvider;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.promo.PromoCodeProvider;
import me.noynto.eosa.event.CollaboratorProvider;
import me.noynto.eosa.event.EventWaitlistEntryProvider;
import org.eclipse.jetty.util.thread.VirtualThreadPool;

public class Bootstrap {

    public static void main(String[] args) {
        Properties properties = Configuration.getProperties();
        String baseUrl = properties.publicBaseUrl().toString();

        // DATASOURCES
        JdbcConfiguration jdbcConfiguration =
            JdbcConfiguration.fromEnvironment();
        //// PROVIDERS
        IdentityProvider identityProvider = jdbcConfiguration.identities();
        IdentitySessionProvider identitySessionProvider =
            jdbcConfiguration.identitySessions();
        JewelProvider jewelProvider = jdbcConfiguration.jewels();
        ImageProvider imageProvider = jdbcConfiguration.images();
        CartProvider cartProvider = jdbcConfiguration.carts();
        MetalColorProvider metalColorProvider = jdbcConfiguration.metalColors();
        CharmProvider charmProvider = jdbcConfiguration.charms();
        CollaboratorProvider collaboratorProvider = jdbcConfiguration.collaborators();
        PromoCodeProvider promoCodeProvider = jdbcConfiguration.promoCodes();
        GiftCardProvider giftCardProvider = jdbcConfiguration.giftCards();
        EventProvider eventProvider = jdbcConfiguration.events();
        EventBookingProvider eventBookingProvider = jdbcConfiguration.eventBookings();
        EventWaitlistEntryProvider eventWaitlistEntryProvider = jdbcConfiguration.eventWaitlistEntries();
        OrderProvider orderProvider = jdbcConfiguration.orders();
        Clock clock = Clock.systemUTC();
        CartShippingRuleProvider shippingRuleProvider =
            new ConfiguredCartShippingRules();

        // CLIENTS
        MailProvider mailProvider = new SmtpSentMails(
            SmtpConfiguration.getProperties(),
            new MailTemplates(properties.publicBaseUrl())
        );
        StripeProperties stripeProperties = StripeConfiguration.getProperties(
            properties
        );
        StripeHttpClient stripeHttpClient = new StripeHttpClient(
            StripeConfiguration.getClient(),
            stripeProperties
        );
        StripeCheckoutSessionResource stripeCheckoutSessionResource =
            new StripeCheckoutSessionResource(stripeHttpClient);
        //// PROVIDERS
        StripeFetchedCheckouts stripeFetchedCheckouts =
            new StripeFetchedCheckouts(stripeCheckoutSessionResource, baseUrl);
        StripeFetchedRefunds stripeFetchedRefunds = new StripeFetchedRefunds(stripeCheckoutSessionResource);
        StripeConnectResource stripeConnectResource = new StripeConnectResource(stripeHttpClient);
        StripeFetchedConnectedAccounts stripeFetchedConnectedAccounts =
            new StripeFetchedConnectedAccounts(stripeConnectResource);
        StripeFetchedTransfers stripeFetchedTransfers = new StripeFetchedTransfers(stripeConnectResource);
        StripeFetchedAccountSignupLinks stripeFetchedAccountSignupLinks =
            new StripeFetchedAccountSignupLinks(stripeConnectResource);

        // UTILS
        CryptProvider cryptProvider = new SecuredCrypts();

        // HANDLER
        CreateJewel createJewel = new CreateJewel(
            identityProvider,
            jewelProvider
        );
        AddImagesToJewel addImagesToJewel = new AddImagesToJewel(
            jewelProvider,
            imageProvider
        );
        RemoveImageFromJewel removeImageFromJewel = new RemoveImageFromJewel(
            identityProvider,
            jewelProvider,
            imageProvider
        );
        ReadJewelIds readJewelIds = new ReadJewelIds(jewelProvider);
        ReadRelatedJewels readRelatedJewels = new ReadRelatedJewels(jewelProvider);
        ReadSitemap readSitemap =new ReadSitemap(jewelProvider, eventProvider, clock);
        ReadJewel readJewel = new ReadJewel(jewelProvider);
        ReadJewels readJewels = new ReadJewels(jewelProvider);
        UpdateTaglineOfJewel updateTaglineOfJewel = new UpdateTaglineOfJewel(
            jewelProvider
        );
        UpdateNameOfJewel updateNameOfJewel = new UpdateNameOfJewel(
            jewelProvider
        );
        UpdatePublishedAtOfJewel updatePublishedAtOfJewel = new UpdatePublishedAtOfJewel(
            jewelProvider,
            clock
        );
        UpdatePriceOfJewel updatePriceOfJewel = new UpdatePriceOfJewel(
            jewelProvider
        );
        UpdateCategoryOfJewel updateCategoryOfJewel = new UpdateCategoryOfJewel(
            jewelProvider
        );
        UpdateStateOfJewel updateStateOfJewel = new UpdateStateOfJewel(
            jewelProvider,
            clock
        );
        DownloadImage downloadImage = new DownloadImage(imageProvider);
        VideoProvider videoProvider = jdbcConfiguration.videos();
        UploadVideoOfJewel uploadVideoOfJewel = new UploadVideoOfJewel(jewelProvider, videoProvider);
        RemoveVideoFromJewel removeVideoFromJewel = new RemoveVideoFromJewel(jewelProvider, videoProvider);
        CollectionProvider collectionProvider = jdbcConfiguration.collections();
        DownloadVideoRange downloadVideoRange = new DownloadVideoRange(videoProvider);
        CreateCollection createCollection = new CreateCollection(collectionProvider);
        UpdateCollection updateCollection = new UpdateCollection(collectionProvider);
        UpdateJewelsOfCollection updateJewelsOfCollection = new UpdateJewelsOfCollection(collectionProvider, jewelProvider);
        UploadCollectionMedia uploadCollectionMedia = new UploadCollectionMedia(collectionProvider, videoProvider, imageProvider);
        PublishCollection publishCollection = new PublishCollection(collectionProvider, jewelProvider, clock);
        ArchiveCollection archiveCollection = new ArchiveCollection(collectionProvider);
        DeleteCollection deleteCollection =new DeleteCollection(collectionProvider, videoProvider, imageProvider);
        ReadCollection readCollection = new ReadCollection(collectionProvider);
        ReadCollections readCollections = new ReadCollections(collectionProvider);
        ReadCollectionJewelChoices readCollectionJewelChoices = new ReadCollectionJewelChoices(collectionProvider, jewelProvider);
        AuthenticateIdentity authenticateIdentity = new AuthenticateIdentity(
            identityProvider,
            identitySessionProvider,
            cryptProvider,
            clock
        );
        EnsureIdentityHasValidSession ensureIdentityHasValidSession =
            new EnsureIdentityHasValidSession(
                identitySessionProvider,
                identityProvider,
                clock
            );
        EnsureIdentityHandler ensureIdentityHandler = new EnsureIdentityHandler(
            ensureIdentityHasValidSession
        );
        PageVideoProvider pageVideoProvider = jdbcConfiguration.pageVideos();
        ReadHome readHome = new ReadHome(jewelProvider, collectionProvider, pageVideoProvider);
        GetOrCreateCart getOrCreateCart = new GetOrCreateCart(
            cartProvider,
            shippingRuleProvider
        );
        ReadCart readCart = new ReadCart(
            cartProvider,
            shippingRuleProvider,
            promoCodeProvider,
            orderProvider,
            giftCardProvider,
            clock
        );
        ApplyGiftCardToCart applyGiftCardToCart = new ApplyGiftCardToCart(
            cartProvider,
            giftCardProvider,
            shippingRuleProvider,
            clock
        );
        RemoveGiftCardFromCart removeGiftCardFromCart = new RemoveGiftCardFromCart(cartProvider);
        ApplyPromoCode applyPromoCode = new ApplyPromoCode(
            cartProvider,
            promoCodeProvider,
            orderProvider,
            shippingRuleProvider,
            clock
        );
        RemovePromoCode removePromoCode = new RemovePromoCode(cartProvider);
        EnsureCartHandler ensureCartHandler = new EnsureCartHandler(
            getOrCreateCart
        );
        AddJewelToCart addJewelToCart = new AddJewelToCart(
            cartProvider,
            jewelProvider,
            metalColorProvider,
            charmProvider,
            shippingRuleProvider
        );
        RemoveJewelFromCart removeJewelFromCart = new RemoveJewelFromCart(
            cartProvider,
            shippingRuleProvider
        );
        UpdateCartItemQuantity updateCartItemQuantity =
            new UpdateCartItemQuantity(cartProvider, shippingRuleProvider);
        InitiateCheckout initiateCheckout = new InitiateCheckout(
            cartProvider,
            stripeFetchedCheckouts,
            shippingRuleProvider,
            promoCodeProvider,
            orderProvider,
            giftCardProvider,
            clock
        );
        ConfirmCheckoutSession confirmCheckoutSession =
            new ConfirmCheckoutSession(
                stripeFetchedCheckouts, cartProvider, orderProvider, giftCardProvider, mailProvider, clock, properties.adminBaseUrl());
        CreateAdministratorIdentity createAdministratorIdentity =
            new CreateAdministratorIdentity(identityProvider, cryptProvider);
        CreateMetalColor createMetalColor = new CreateMetalColor(
            metalColorProvider
        );
        AddImageToMetalColor addImageToMetalColor = new AddImageToMetalColor(
            metalColorProvider,
            imageProvider
        );
        ReadMetalColor readMetalColor = new ReadMetalColor(metalColorProvider);
        ReadMetalColors readMetalColors = new ReadMetalColors(
            metalColorProvider
        );
        CreateCharm createCharm = new CreateCharm(charmProvider);
        AddImageToCharm addImageToCharm = new AddImageToCharm(
            charmProvider,
            imageProvider
        );
        ReadCharm readCharm = new ReadCharm(charmProvider);
        ReadCharms readCharms = new ReadCharms(charmProvider);
        ReadJewelSelection readJewelSelection = new ReadJewelSelection(jewelProvider, metalColorProvider, charmProvider);
        UpdateCharm updateCharm = new UpdateCharm(charmProvider);
        DeleteCharm deleteCharm = new DeleteCharm(charmProvider);
        CreatePromoCode createPromoCode = new CreatePromoCode(promoCodeProvider, clock);
        ReadPromoCodes readPromoCodes = new ReadPromoCodes(promoCodeProvider, orderProvider);
        ReadPromoCode readPromoCode = new ReadPromoCode(promoCodeProvider, orderProvider);
        DeletePromoCode deletePromoCode = new DeletePromoCode(promoCodeProvider, orderProvider);
        UpdatePromoCode updatePromoCode = new UpdatePromoCode(promoCodeProvider);
        SetPromoCodeActive setPromoCodeActive = new SetPromoCodeActive(promoCodeProvider);
        int giftCardValidityDays = Integer.parseInt(
            System.getenv().getOrDefault("EOSA_GIFT_CARD_VALIDITY_DAYS", "365")
        );
        BigDecimal giftCardMinimumAmount = new BigDecimal(
            System.getenv().getOrDefault("EOSA_GIFT_CARD_MIN_AMOUNT", "10")
        );
        BigDecimal giftCardMaximumAmount = new BigDecimal(
            System.getenv().getOrDefault("EOSA_GIFT_CARD_MAX_AMOUNT", "200")
        );
        List<Integer> giftCardAmounts = Arrays.stream(
            System.getenv().getOrDefault("EOSA_GIFT_CARD_AMOUNTS", "25,50,100").split(",")
        ).map(value -> Integer.parseInt(value.strip())).toList();
        IssueGiftCardByAdmin issueGiftCardByAdmin = new IssueGiftCardByAdmin(
            giftCardProvider,
            clock,
            giftCardValidityDays
        );
        PurchaseGiftCard purchaseGiftCard = new PurchaseGiftCard(
            giftCardProvider,
            stripeFetchedCheckouts,
            clock,
            giftCardValidityDays,
            giftCardMinimumAmount,
            giftCardMaximumAmount
        );
        ConfirmGiftCardPayment confirmGiftCardPayment = new ConfirmGiftCardPayment(
            giftCardProvider,
            stripeFetchedCheckouts,
            mailProvider,
            clock,
            giftCardValidityDays,
            properties.publicBaseUrl()
        );
        SettleGiftCards settleGiftCards = new SettleGiftCards(
            giftCardProvider,
            stripeFetchedCheckouts,
            mailProvider,
            clock,
            giftCardValidityDays,
            properties.publicBaseUrl()
        );
        ReadGiftCardByToken readGiftCardByToken = new ReadGiftCardByToken(giftCardProvider, clock);
        GiftCardOffer giftCardOffer = new GiftCardOffer(
            giftCardAmounts,
            giftCardMinimumAmount,
            giftCardMaximumAmount,
            giftCardValidityDays
        );
        GiftCardPurchasePage giftCardPurchasePage = new GiftCardPurchasePage(baseUrl, giftCardOffer);
        ReadGiftCards readGiftCards = new ReadGiftCards(giftCardProvider);
        ReadGiftCard readGiftCard = new ReadGiftCard(giftCardProvider, orderProvider);
        VoidGiftCard voidGiftCard = new VoidGiftCard(giftCardProvider, clock);
        RestoreGiftCardBalance restoreGiftCardBalance = new RestoreGiftCardBalance(giftCardProvider, clock);
        SpendGiftCardAtEvent spendGiftCardAtEvent = new SpendGiftCardAtEvent(giftCardProvider, clock);
        CreateCollaborator createCollaborator = new CreateCollaborator(collaboratorProvider);
        ReadCollaborators readCollaborators = new ReadCollaborators(collaboratorProvider);
        ReadCollaborator readCollaborator = new ReadCollaborator(collaboratorProvider);
        UpdateCollaborator updateCollaborator = new UpdateCollaborator(collaboratorProvider);
        UpdateDefaultsOfCollaborator updateDefaultsOfCollaborator =
            new UpdateDefaultsOfCollaborator(collaboratorProvider);
        UpdateStripeAccountOfCollaborator updateStripeAccountOfCollaborator =
            new UpdateStripeAccountOfCollaborator(collaboratorProvider);
        ReadStripeAccountOfCollaborator readStripeAccountOfCollaborator =
            new ReadStripeAccountOfCollaborator(collaboratorProvider, stripeFetchedConnectedAccounts);
        AddImageToCollaborator addImageToCollaborator = new AddImageToCollaborator(
            collaboratorProvider,
            imageProvider
        );
        ReadOrders readOrders = new ReadOrders(orderProvider, clock);
        ReadDashboardTodo readDashboardTodo = new ReadDashboardTodo(orderProvider, clock);
        ReadDashboardAlerts readDashboardAlerts = new ReadDashboardAlerts(orderProvider, giftCardProvider, clock);
        ReadDashboardMonth readDashboardMonth = new ReadDashboardMonth(orderProvider, clock);
        ReadDashboardOffers readDashboardOffers = new ReadDashboardOffers(
            giftCardProvider,
            promoCodeProvider,
            orderProvider,
            jewelProvider,
            clock
        );
        ReadOrder readOrder = new ReadOrder(
            orderProvider,
            clock,
            Configuration.getDefaultParcel()
        );
        MondialRelayConnectProperties mondialRelayProperties =
            MondialRelayConnectConfiguration.getProperties();
        MondialRelayTrackingProperties mondialRelayTrackingProperties =
            MondialRelayConnectConfiguration.getTrackingProperties();
        ShippingLabelProvider shippingLabelProvider =
            new MondialRelayFetchedShippingLabels(
                new MondialRelayShipmentResource(
                    MondialRelayConnectConfiguration.getClient(),
                    mondialRelayProperties
                ),
                mondialRelayProperties,
                new MondialRelayTrackingResource(
                    MondialRelayConnectConfiguration.getClient(),
                    mondialRelayTrackingProperties
                ),
                mondialRelayTrackingProperties
            );
        CraftOrder craftOrder = new CraftOrder(
            orderProvider,
            shippingLabelProvider,
            clock
        );
        ReadOrderLabel readOrderLabel = new ReadOrderLabel(orderProvider);
        TrackOrderShipments trackOrderShipments = new TrackOrderShipments(
            orderProvider,
            shippingLabelProvider,
            mailProvider,
            clock
        );
        CraftOrderForHandDelivery craftOrderForHandDelivery = new CraftOrderForHandDelivery(orderProvider, clock);
        HandOverOrder handOverOrder = new HandOverOrder(orderProvider, clock);
        PurgeOrderPersonalData purgeOrderPersonalData = new PurgeOrderPersonalData(orderProvider, clock);
        ShipOrder shipOrder = new ShipOrder(orderProvider, mailProvider, clock);
        DeliverOrder deliverOrder = new DeliverOrder(orderProvider, clock);
        CancelOrder cancelOrder = new CancelOrder(orderProvider, clock);
        SettleOrders settleOrders = new SettleOrders(
            stripeFetchedCheckouts, orderProvider, giftCardProvider, mailProvider, clock, properties.adminBaseUrl());
        ArchiveCollaborator archiveCollaborator = new ArchiveCollaborator(collaboratorProvider);
        ReadEvents readEvents = new ReadEvents(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            clock
        );
        ReadEventsPage readEventsPage = new ReadEventsPage(eventProvider, pageVideoProvider, clock);
        ReadPageVideo readPageVideo = new ReadPageVideo(pageVideoProvider);
        UploadPageVideo uploadPageVideo = new UploadPageVideo(pageVideoProvider, videoProvider, imageProvider);
        RemovePageVideo removePageVideo = new RemovePageVideo(pageVideoProvider, videoProvider, imageProvider);
        ReadUpcomingEventIds readUpcomingEventIds = new ReadUpcomingEventIds(
            eventProvider,
            clock
        );
        JoinEventWaitlist joinEventWaitlist = new JoinEventWaitlist(
            eventProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            clock
        );
        LeaveEventWaitlist leaveEventWaitlist = new LeaveEventWaitlist(eventWaitlistEntryProvider, clock);
        ReadEventWaitlistEntry readEventWaitlistEntry = new ReadEventWaitlistEntry(
            eventWaitlistEntryProvider,
            eventProvider,
            collaboratorProvider
        );
        ReadEventWaitlist readEventWaitlist = new ReadEventWaitlist(eventWaitlistEntryProvider);
        ReadEvent readEvent = new ReadEvent(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            clock
        );
        UpdateContactOfCollaborator updateContactOfCollaborator = new UpdateContactOfCollaborator(collaboratorProvider);
        InviteCollaboratorToStripe inviteCollaboratorToStripe = new InviteCollaboratorToStripe(
            collaboratorProvider,
            stripeFetchedConnectedAccounts,
            clock
        );
        ReadStripeSignup readStripeSignup = new ReadStripeSignup(collaboratorProvider, stripeFetchedConnectedAccounts, clock);
        StartStripeSignup startStripeSignup = new StartStripeSignup(
            collaboratorProvider,
            stripeFetchedConnectedAccounts,
            stripeFetchedAccountSignupLinks,
            clock
        );
        ReadCollaboratorEvents readCollaboratorEvents = new ReadCollaboratorEvents(
            eventProvider,
            eventBookingProvider
        );
        ReadEventPayout readEventPayout = new ReadEventPayout(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            stripeFetchedConnectedAccounts,
            clock
        );
        PayEventCollaborator payEventCollaborator = new PayEventCollaborator(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            stripeFetchedTransfers,
            clock
        );
        QuoteEventBooking quoteEventBooking = new QuoteEventBooking(
            eventProvider,
            eventBookingProvider,
            giftCardProvider,
            clock
        );
        CreateEvent createEvent = new CreateEvent(
            collaboratorProvider,
            eventProvider,
            clock
        );
        UpdateEvent updateEvent = new UpdateEvent(
            collaboratorProvider,
            eventProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        CancelEvent cancelEvent = new CancelEvent(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ReadEventActivityAmounts readEventActivityAmounts =
            new ReadEventActivityAmounts(eventProvider, collaboratorProvider, eventBookingProvider, clock);
        RefundEventBooking refundEventBooking = new RefundEventBooking(eventBookingProvider, clock);
        CancelEventBookingByAdmin cancelEventBookingByAdmin = new CancelEventBookingByAdmin(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider,
            eventWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        RemindEventWaitlist remindEventWaitlist = new RemindEventWaitlist(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        CancelEventBookingByParticipant cancelEventBookingByParticipant = new CancelEventBookingByParticipant(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider,
            eventWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );

        SendTestEmail sendTestEmail = new SendTestEmail(mailProvider);
        RequestEventBooking requestEventBooking = new RequestEventBooking(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            giftCardProvider,
            stripeFetchedCheckouts,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ReadEventBooking readEventBooking = new ReadEventBooking(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider
        );
        ReadEventBookings readEventBookings = new ReadEventBookings(eventBookingProvider, eventProvider);
        ConfirmEventBookingPayment confirmEventBookingPayment = new ConfirmEventBookingPayment(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider,
            eventWaitlistEntryProvider,
            giftCardProvider,
            stripeFetchedCheckouts,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ConfirmFreeEventBooking confirmFreeEventBooking = new ConfirmFreeEventBooking(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider,
            eventWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ExpirePendingEventBookings expirePendingEventBookings = new ExpirePendingEventBookings(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider,
            eventWaitlistEntryProvider,
            giftCardProvider,
            stripeFetchedCheckouts,
            stripeFetchedRefunds,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        MarkEventBookingAttended markEventBookingAttended =
            new MarkEventBookingAttended(eventBookingProvider, eventProvider, clock);
        MarkEventBookingNoShow markEventBookingNoShow =
            new MarkEventBookingNoShow(eventBookingProvider, eventProvider, clock);
        MarkAllEventBookingsAttended markAllEventBookingsAttended =
            new MarkAllEventBookingsAttended(eventBookingProvider, eventProvider, clock);
        PurgeEventPersonalData purgeEventPersonalData = new PurgeEventPersonalData(
            eventProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            clock
        );
        AnnounceEventBookingOpenings announceEventBookingOpenings = new AnnounceEventBookingOpenings(
            eventProvider,
            collaboratorProvider,
            eventBookingProvider,
            eventWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        SendEventReminders sendEventReminders = new SendEventReminders(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        RetryEventEmails retryEventEmails = new RetryEventEmails(
            eventBookingProvider,
            eventProvider,
            collaboratorProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );

        // TASK
        // Runs every activated one-shot task before exiting once — each task used to call
        // Runtime.getRuntime().exit() itself, which killed the JVM before a second activated
        // task ever ran.
        boolean ranOneShotTask = false;
        boolean oneShotTasksSucceeded = true;
        if (CreateDefaultAdministratorIdentityTask.activate()) {
            oneShotTasksSucceeded &= new CreateDefaultAdministratorIdentityTask(
                createAdministratorIdentity,
                properties
            ).task();
            ranOneShotTask = true;
        }
        if (SendTestEmailTask.activate()) {
            oneShotTasksSucceeded &= new SendTestEmailTask(sendTestEmail).task();
            ranOneShotTask = true;
        }
        if (ExpirePendingEventBookingsTask.activate()) {
            oneShotTasksSucceeded &= new ExpirePendingEventBookingsTask(expirePendingEventBookings).task();
            ranOneShotTask = true;
        }
        if (PurgeEventPersonalDataTask.activate()) {
            oneShotTasksSucceeded &= new PurgeEventPersonalDataTask(purgeEventPersonalData).task();
            ranOneShotTask = true;
        }
        if (AnnounceEventBookingOpeningsTask.activate()) {
            oneShotTasksSucceeded &= new AnnounceEventBookingOpeningsTask(announceEventBookingOpenings).task();
            ranOneShotTask = true;
        }
        if (SendEventRemindersTask.activate()) {
            oneShotTasksSucceeded &= new SendEventRemindersTask(sendEventReminders).task();
            ranOneShotTask = true;
        }
        if (RetryEventEmailsTask.activate()) {
            oneShotTasksSucceeded &= new RetryEventEmailsTask(retryEventEmails).task();
            ranOneShotTask = true;
        }
        if (SettleOrdersTask.activate()) {
            oneShotTasksSucceeded &= new SettleOrdersTask(settleOrders).task();
            ranOneShotTask = true;
        }
        if (SettleGiftCardsTask.activate()) {
            oneShotTasksSucceeded &= new SettleGiftCardsTask(settleGiftCards).task();
            ranOneShotTask = true;
        }
        if (TrackOrderShipmentsTask.activate()) {
            oneShotTasksSucceeded &= new TrackOrderShipmentsTask(trackOrderShipments).task();
            ranOneShotTask = true;
        }
        if (PurgeOrderPersonalDataTask.activate()) {
            oneShotTasksSucceeded &= new PurgeOrderPersonalDataTask(purgeOrderPersonalData).task();
            ranOneShotTask = true;
        }
        if (ranOneShotTask) {
            Runtime.getRuntime().exit(oneShotTasksSucceeded ? 0 : 1);
        }

        var pub = Javalin.create(javalinConfig -> {
            javalinConfig.jetty.port = properties.publicPort();
            // Virtual threads (Java 25): one cheap thread per request, capped at 250 concurrent requests.
            VirtualThreadPool publicThreadPool = new VirtualThreadPool(250);
            publicThreadPool.setName("public");
            javalinConfig.jetty.threadPool = publicThreadPool;
            javalinConfig.staticFiles.add(
                "/public",
                io.javalin.http.staticfiles.Location.CLASSPATH
            );
            // Every public template gets the current year (footer copyright), from the clock.
            FileRenderer publicMustache = new JavalinMustache(
                new DefaultMustacheFactory("templates")
            );
            javalinConfig.fileRenderer((filePath, model, ctx) -> {
                Map<String, Object> modelWithYear = new HashMap<>(model);
                modelWithYear.put("currentYear", clock.instant().atZone(BusinessTime.ZONE).getYear());
                return publicMustache.render(filePath, modelWithYear, ctx);
            });
            javalinConfig.routes.before(SecureRequestHandler.of(properties.publicBaseUrl()));
            // Les messageries chargent les polices des e-mails depuis une autre origine.
            javalinConfig.routes.before("/fonts/*", ctx -> ctx.header("Access-Control-Allow-Origin", "*"));
            javalinConfig.routes.get(
                "/",
                new GetIndexHandler(readHome, baseUrl)
            );
            javalinConfig.routes.get(
                "/jewels/latest",
                new GetLatestJewelsHandler(readJewelIds)
            );
            javalinConfig.routes.get(
                "/jewels",
                new GetJewelsHandler(
                    readJewelIds,
                    Set.of(),
                    "Tous les produits",
                    baseUrl
                )
            );
            javalinConfig.routes.get(
                "/jewels/necklaces",
                new GetJewelsHandler(
                    readJewelIds,
                    Set.of(JewelCategory.NECKLACE),
                    "Tous les colliers",
                    baseUrl
                )
            );
            javalinConfig.routes.get(
                "/jewels/bracelets",
                new GetJewelsHandler(
                    readJewelIds,
                    Set.of(JewelCategory.BRACELET),
                    "Tous les bracelets",
                    baseUrl
                )
            );
            javalinConfig.routes.get(
                "/jewels/{id}",
                new GetJewelHandler(readJewel, baseUrl)
            );
            javalinConfig.routes.get(
                "/jewels/{id}/card",
                new GetJewelCardHandler(readJewel)
            );
            javalinConfig.routes.get(
                "/jewels/{id}/related",
                new GetRelatedJewelsHandler(readRelatedJewels)
            );
            javalinConfig.routes.get(
                "/jewels/{id}/selection",
                new GetJewelSelectionHandler(readJewelSelection)
            );
            javalinConfig.routes.get(
                "/customization/metal-colors",
                new GetMetalColorOptionsHandler(readMetalColors)
            );
            javalinConfig.routes.get(
                "/customization/charms",
                new GetCharmOptionsHandler(readCharms)
            );
            javalinConfig.routes.get(
                "/images/{id}",
                new GetImageHandler(downloadImage)
            );
            javalinConfig.routes.get(
                "/videos/{id}",
                new GetVideoHandler(downloadVideoRange)
            );

            // SEO
            javalinConfig.routes.get("/robots.txt", ctx ->
                ctx
                    .contentType("text/plain")
                    .result(
                        "User-agent: *\n" +
                            "Disallow: /cart\n" +
                            "Disallow: /checkout/\n" +
                            "Disallow: /events/bookings/\n" +
                            "Disallow: /collaborators/\n" +
                            "Disallow: /events/waitlist/\n" +
                            "\n" +
                            "Sitemap: " +
                            baseUrl +
                            "/sitemap.xml\n"
                    )
            );
            javalinConfig.routes.get(
                "/sitemap.xml",
                new GetSitemapHandler(readSitemap, baseUrl)
            );

            // LEGAL PART
            javalinConfig.routes.get("/legal", context ->
                context.render(
                    "legal.mustache",
                    Map.of(
                        "title",
                        "Eosa — Mentions légales",
                        "description",
                        "Mentions légales du site Eosa.",
                        "ogImageUrl",
                        baseUrl + "/hero.webp",
                        "canonicalUrl",
                        baseUrl + context.path()
                    )
                )
            );
            javalinConfig.routes.get("/terms", context -> {
                Map<String, Object> model = new HashMap<>(giftCardOffer.textModel());
                model.put("title", "Eosa — Conditions générales de vente");
                model.put("description", "Conditions générales de vente du site Eosa.");
                model.put("ogImageUrl", baseUrl + "/hero.webp");
                model.put("canonicalUrl", baseUrl + context.path());
                model.put("bookingOpeningDays", Event.BOOKING_OPENING_DAYS);
                context.render("cgv.mustache", model);
            });
            javalinConfig.routes.get("/privacy", context -> {
                Map<String, Object> model = new HashMap<>();
                model.put("title", "Eosa — Politique de confidentialité");
                model.put("description", "Politique de confidentialité du site Eosa.");
                model.put("ogImageUrl", baseUrl + "/hero.webp");
                model.put("canonicalUrl", baseUrl + context.path());
                context.render("privacy.mustache", model);
            });

            // BRAND PAGES
            javalinConfig.routes.get("/about", new GetAboutHandler(readPageVideo, baseUrl));
            // Avant « /events/{id} » : « upcoming » ne doit pas être pris pour un identifiant.
            javalinConfig.routes.get(
                "/events/upcoming",
                new GetUpcomingEventsHandler(readUpcomingEventIds)
            );
            javalinConfig.routes.get(
                "/events/{id}",
                new GetEventHandler(readEvent, clock, baseUrl)
            );
            // 5 demandes (réservation ou liste d'attente) par heure et par adresse IP.
            RequestRateLimiter eventRequestRateLimiter = new RequestRateLimiter(5, Duration.ofHours(1), clock);
            javalinConfig.routes.post(
                "/events/{id}/bookings",
                new PostEventBookingHandler(requestEventBooking, eventRequestRateLimiter, baseUrl)
            );
            javalinConfig.routes.post(
                "/events/{id}/waitlist",
                new PostEventWaitlistHandler(joinEventWaitlist, eventRequestRateLimiter, baseUrl)
            );
            javalinConfig.routes.get(
                "/events/waitlist/{token}/leave",
                new GetEventWaitlistLeaveHandler(readEventWaitlistEntry, baseUrl)
            );
            javalinConfig.routes.post(
                "/events/waitlist/{token}/leave",
                new PostEventWaitlistLeaveHandler(leaveEventWaitlist)
            );
            javalinConfig.routes.get(
                "/events/bookings/{token}",
                new GetEventBookingHandler(readEventBooking, clock, baseUrl)
            );
            javalinConfig.routes.post(
                "/events/bookings/{token}/confirm",
                new PostEventBookingConfirmHandler(confirmFreeEventBooking)
            );
            javalinConfig.routes.get(
                "/events/bookings/{token}/paid",
                new GetEventBookingPaidHandler(confirmEventBookingPayment)
            );
            javalinConfig.routes.get(
                "/events/bookings/{token}/cancel",
                new GetEventBookingCancelHandler(readEventBooking, clock, baseUrl)
            );
            javalinConfig.routes.post(
                "/events/bookings/{token}/cancel",
                new PostEventBookingCancelHandler(cancelEventBookingByParticipant)
            );
            javalinConfig.routes.get(
                "/events",
                new GetEventsHandler(readEventsPage, baseUrl)
            );
            // Le devis sans code n'est pas limité ; chaque essai de code compte, avec le compteur des cartes cadeau du panier.
            // Un code de 12 caractères aléatoires n'est pas devinable ; la limite empêche d'essayer.
            RequestRateLimiter cartGiftCardRateLimiter = new RequestRateLimiter(10, Duration.ofHours(1), clock);
            javalinConfig.routes.get(
                "/events/{id}/quote",
                new GetEventBookingQuoteHandler(quoteEventBooking, cartGiftCardRateLimiter)
            );
            javalinConfig.routes.get(
                "/events/{id}/card",
                new GetEventCardHandler(readEvent, clock)
            );

            // Inscription d'un collaborateur chez Stripe, par le lien qu'on lui a transmis.
            javalinConfig.routes.get("/collaborators/signup/{token}", new GetStripeSignupHandler(readStripeSignup, baseUrl));
            javalinConfig.routes.post("/collaborators/signup/{token}", new PostStripeSignupHandler(startStripeSignup, baseUrl));

            // Anciennes adresses des évènements.
            var redirectFormerWorkshopUrl = new RedirectFormerWorkshopUrlHandler();
            javalinConfig.routes.get("/workshops", redirectFormerWorkshopUrl);
            javalinConfig.routes.get("/workshops/<path>", redirectFormerWorkshopUrl);
            javalinConfig.routes.post("/workshops/<path>", redirectFormerWorkshopUrl);

            // HELP PAGES
            javalinConfig.routes.get("/returns", context ->
                context.render(
                    "returns.mustache",
                    Map.of(
                        "title",
                        "Eosa — Retours",
                        "description",
                        "14 jours pour changer d'avis, frais de retour offerts.",
                        "ogImageUrl",
                        baseUrl + "/hero.webp",
                        "canonicalUrl",
                        baseUrl + context.path()
                    )
                )
            );
            javalinConfig.routes.get("/faq", context -> {
                Map<String, Object> model = new HashMap<>(giftCardOffer.textModel());
                model.put("title", "Eosa — Questions fréquentes");
                model.put("description", "Livraison, retours, entretien des bijoux : toutes les réponses à vos questions.");
                model.put("ogImageUrl", baseUrl + "/hero.webp");
                model.put("canonicalUrl", baseUrl + context.path());
                model.put("bookingOpeningDays", Event.BOOKING_OPENING_DAYS);
                context.render("faq.mustache", model);
            });
            javalinConfig.routes.get("/contact", context ->
                context.render(
                    "contact.mustache",
                    Map.of(
                        "title",
                        "Eosa — Contact",
                        "description",
                        "Une question ? Écrivez-nous, nous répondons sous 48h.",
                        "ogImageUrl",
                        baseUrl + "/hero.webp",
                        "canonicalUrl",
                        baseUrl + context.path()
                    )
                )
            );

            // SHIPPING
            javalinConfig.routes.get(
                "/shipping",
                new GetShippingPageHandler(shippingRuleProvider, baseUrl)
            );
            javalinConfig.routes.get(
                "/shipping/banner",
                new GetShippingBannerHandler(shippingRuleProvider)
            );
            javalinConfig.routes.get(
                "/shipping/info",
                new GetShippingInfoHandler(shippingRuleProvider)
            );

            // Hors de « /cart* » : compter les articles ne doit pas créer de panier à chaque visiteur.
            javalinConfig.routes.get(
                "/header/cart-count",
                new GetCartCountHandler(readCart)
            );

            // CART PART
            javalinConfig.routes.before("/cart*", ensureCartHandler);
            javalinConfig.routes.get(
                "/cart",
                new GetCartHandler(readCart, baseUrl)
            );
            javalinConfig.routes.post(
                "/cart/items/{jewel-id}",
                new PostCartItemHandler(addJewelToCart)
            );
            javalinConfig.routes.post(
                "/cart/promo-code",
                new PostCartPromoCodeHandler(applyPromoCode)
            );
            javalinConfig.routes.delete(
                "/cart/promo-code",
                new DeleteCartPromoCodeHandler(removePromoCode)
            );
            javalinConfig.routes.post(
                "/cart/gift-card",
                new PostCartGiftCardHandler(applyGiftCardToCart, cartGiftCardRateLimiter)
            );
            javalinConfig.routes.delete(
                "/cart/gift-card",
                new DeleteCartGiftCardHandler(removeGiftCardFromCart)
            );
            javalinConfig.routes.patch(
                "/cart/items/{item-id}",
                new PatchCartItemQuantityHandler(updateCartItemQuantity)
            );
            javalinConfig.routes.delete(
                "/cart/items/{item-id}",
                new DeleteCartItemHandler(removeJewelFromCart)
            );

            // CHECKOUT PART
            javalinConfig.routes.post(
                "/checkout",
                new PostCheckoutSessionHandler(initiateCheckout)
            );
            javalinConfig.routes.get(
                "/checkout/success",
                new GetCheckoutSuccessHandler(confirmCheckoutSession, baseUrl)
            );

            // GIFT CARD PART
            RequestRateLimiter giftCardRateLimiter = new RequestRateLimiter(5, Duration.ofHours(1), clock);
            javalinConfig.routes.get(
                "/gift-cards",
                new GetGiftCardPurchaseHandler(giftCardPurchasePage)
            );
            javalinConfig.routes.post(
                "/gift-cards",
                new PostGiftCardHandler(purchaseGiftCard, giftCardRateLimiter, giftCardPurchasePage)
            );
            javalinConfig.routes.get(
                "/gift-cards/success",
                new GetGiftCardSuccessHandler(confirmGiftCardPayment, baseUrl)
            );
            javalinConfig.routes.get(
                "/gift-cards/{token}",
                new GetGiftCardHandler(readGiftCardByToken, clock, baseUrl)
            );
        });
        pub.start();

        // Administration runs on its own port so it can be kept off the public network.
        var admin = Javalin.create(javalinConfig -> {
            javalinConfig.jetty.port = properties.adminPort();
            // Single-user back office: virtual threads capped at 16 concurrent requests.
            VirtualThreadPool adminThreadPool = new VirtualThreadPool(16);
            adminThreadPool.setName("admin");
            javalinConfig.jetty.threadPool = adminThreadPool;
            javalinConfig.staticFiles.add(
                "/public",
                io.javalin.http.staticfiles.Location.CLASSPATH
            );
            // Every admin template gets the public site URL (used by the "Voir le site" link).
            FileRenderer mustache = new JavalinMustache(
                new DefaultMustacheFactory("templates")
            );
            javalinConfig.fileRenderer((filePath, model, ctx) -> {
                Map<String, Object> modelWithPublicUrl = new HashMap<>(model);
                modelWithPublicUrl.put("publicUrl", baseUrl);
                return mustache.render(filePath, modelWithPublicUrl, ctx);
            });
            javalinConfig.routes.before(SecureRequestHandler.of(properties.adminBaseUrl()));
            javalinConfig.routes.get("/", new GetAdminDashboardHandler(clock));
            javalinConfig.routes.get("/figures", new GetAdminFiguresHandler());
            // Les blocs du tableau de bord, chargés par htmx : un cas d'usage par bloc.
            javalinConfig.routes.get("/dashboard/alerts", new GetAdminDashboardAlertsHandler(readDashboardAlerts));
            javalinConfig.routes.get("/dashboard/todo", new GetAdminDashboardTodoHandler(readDashboardTodo));
            javalinConfig.routes.get("/dashboard/month", new GetAdminDashboardMonthHandler(readDashboardMonth));
            javalinConfig.routes.get("/dashboard/offers", new GetAdminDashboardOffersHandler(readDashboardOffers));
            javalinConfig.routes.get(
                "/images/{id}",
                new GetImageHandler(downloadImage)
            );
            javalinConfig.routes.get("/sign-in", ctx ->
                ctx.render(
                    "sign-in.mustache",
                    Map.of("hasError", ctx.queryParam("error") != null)
                )
            );
            javalinConfig.routes.post(
                "/sign-in",
                new PostSignInHandler(
                    authenticateIdentity,
                    "https".equalsIgnoreCase(properties.adminBaseUrl().getScheme())
                )
            );
            javalinConfig.routes.before(ensureIdentityHandler);
            javalinConfig.routes.get(
                "/orders",
                new GetAdminOrdersHandler(readOrders)
            );
            // Avant « /orders/{id} » : « badge » ne doit pas être pris pour un identifiant.
            javalinConfig.routes.get(
                "/orders/badge",
                new GetAdminOrdersBadgeHandler(readOrders)
            );
            javalinConfig.routes.get(
                "/orders/{id}",
                new GetAdminOrderHandler(readOrder)
            );
            javalinConfig.routes.post(
                "/orders/{id}/craft",
                new PostOrderCraftHandler(craftOrder)
            );
            javalinConfig.routes.post(
                "/orders/{id}/craft-hand-delivery",
                new PostOrderCraftForHandDeliveryHandler(craftOrderForHandDelivery)
            );
            javalinConfig.routes.post(
                "/orders/{id}/hand-over",
                new PostOrderHandOverHandler(handOverOrder)
            );
            javalinConfig.routes.get(
                "/orders/{id}/label",
                new GetAdminOrderLabelHandler(readOrderLabel)
            );
            javalinConfig.routes.post(
                "/orders/{id}/ship",
                new PostOrderShipHandler(shipOrder)
            );
            javalinConfig.routes.post(
                "/orders/{id}/deliver",
                new PostOrderDeliverHandler(deliverOrder)
            );
            javalinConfig.routes.post(
                "/orders/{id}/cancel",
                new PostOrderCancelHandler(cancelOrder)
            );
            javalinConfig.routes.get(
                "/jewels",
                new GetAdminJewelsHandler(readJewels)
            );
            javalinConfig.routes.post(
                "/jewels",
                new CreateJewelHandler(createJewel)
            );
            javalinConfig.routes.get("/jewels/new", new GetAdminFormHandler("admin/jewel-new.mustache", "Nouveau bijou"));
            javalinConfig.routes.get("/jewels/{id}/edit/{field}", new GetAdminJewelFieldHandler(readJewel));
            javalinConfig.routes.get(
                "/jewels/{id}",
                new GetAdminJewelHandler(readJewel)
            );
            javalinConfig.routes.post("/jewels/{id}/video", new UploadVideoOfJewelHandler(uploadVideoOfJewel));
            javalinConfig.routes.delete("/jewels/{id}/video", new DeleteVideoOfJewelHandler(removeVideoFromJewel));
            javalinConfig.routes.post(
                "/jewels/{id}/images",
                new AddImagesToJewelHandler(addImagesToJewel)
            );
            javalinConfig.routes.delete(
                "/jewels/{jewel-id}/images/{image-id}",
                new DeleteImageOfJewelHandler(removeImageFromJewel)
            );
            javalinConfig.routes.patch(
                "/jewels/{jewel-id}/name",
                new PatchNameOfJewelHandler(updateNameOfJewel)
            );
            javalinConfig.routes.patch(
                "/jewels/{jewel-id}/tagline",
                new PatchTaglineOfJewelHandler(updateTaglineOfJewel)
            );
            javalinConfig.routes.patch(
                "/jewels/{jewel-id}/published-at",
                new PatchPublishedAtOfJewelHandler(updatePublishedAtOfJewel)
            );
            javalinConfig.routes.patch(
                "/jewels/{jewel-id}/price",
                new PatchPriceOfJewelHandler(updatePriceOfJewel)
            );
            javalinConfig.routes.patch(
                "/jewels/{jewel-id}/category",
                new PatchCategoryOfJewelHandler(updateCategoryOfJewel)
            );
            javalinConfig.routes.patch(
                "/jewels/{jewel-id}/state",
                new PatchStateOfJewelHandler(updateStateOfJewel)
            );
            javalinConfig.routes.get("/metal-colors/new", new GetAdminFormHandler("admin/metal-color-new.mustache", "Nouvelle couleur"));
            javalinConfig.routes.get("/metal-colors/{id}", new GetAdminMetalColorHandler(readMetalColor));
            javalinConfig.routes.get(
                "/metal-colors",
                new GetAdminMetalColorsHandler(readMetalColors)
            );
            javalinConfig.routes.post(
                "/metal-colors",
                new CreateMetalColorHandler(createMetalColor)
            );
            javalinConfig.routes.post(
                "/metal-colors/{id}/image",
                new AddImageToMetalColorHandler(addImageToMetalColor)
            );
            javalinConfig.routes.get("/charms/new", new GetAdminFormHandler("admin/charm-new.mustache", "Nouvelle breloque"));
            javalinConfig.routes.get("/charms/{id}", new GetAdminCharmHandler(readCharm));
            javalinConfig.routes.get(
                "/charms",
                new GetAdminCharmsHandler(readCharms)
            );
            javalinConfig.routes.post(
                "/charms",
                new CreateCharmHandler(createCharm)
            );
            javalinConfig.routes.post(
                "/charms/{id}/image",
                new AddImageToCharmHandler(addImageToCharm)
            );
            javalinConfig.routes.patch(
                "/charms/{id}",
                new UpdateCharmHandler(updateCharm)
            );
            javalinConfig.routes.delete(
                "/charms/{id}",
                new DeleteCharmHandler(deleteCharm)
            );
            javalinConfig.routes.get(
                "/promo-codes",
                new GetAdminPromoCodesHandler(readPromoCodes, clock)
            );
            javalinConfig.routes.post(
                "/promo-codes",
                new CreatePromoCodeHandler(createPromoCode)
            );
            javalinConfig.routes.get("/promo-codes/new", new GetAdminFormHandler("admin/promo-code-new.mustache", "Nouveau code"));
            javalinConfig.routes.get("/promo-codes/{id}", new GetAdminPromoCodeHandler(readPromoCode, clock, "admin/promo-code.mustache"));
            javalinConfig.routes.get("/promo-codes/{id}/usages", new GetAdminPromoCodeHandler(readPromoCode, clock, "admin/promo-code-usages.mustache"));
            javalinConfig.routes.get("/promo-codes/{id}/edit/{section}", new GetAdminPromoCodeHandler(readPromoCode, clock, "admin/promo-code-edit.mustache"));
            javalinConfig.routes.patch(
                "/promo-codes/{id}",
                new UpdatePromoCodeHandler(updatePromoCode)
            );
            javalinConfig.routes.delete(
                "/promo-codes/{id}",
                new DeletePromoCodeHandler(deletePromoCode)
            );
            javalinConfig.routes.post(
                "/promo-codes/{id}/activate",
                new SetPromoCodeActiveHandler(setPromoCodeActive, true)
            );
            javalinConfig.routes.post(
                "/promo-codes/{id}/deactivate",
                new SetPromoCodeActiveHandler(setPromoCodeActive, false)
            );
            javalinConfig.routes.get(
                "/gift-cards",
                new GetAdminGiftCardsHandler(readGiftCards, clock)
            );
            javalinConfig.routes.post(
                "/gift-cards",
                new IssueGiftCardHandler(issueGiftCardByAdmin)
            );
            javalinConfig.routes.get("/gift-cards/new", new GetAdminFormHandler("admin/gift-card-new.mustache", "Offrir une carte"));
            javalinConfig.routes.get("/gift-cards/{id}", new GetAdminGiftCardHandler(readGiftCard, clock, "admin/gift-card.mustache"));
            javalinConfig.routes.get("/gift-cards/{id}/use", new GetAdminGiftCardHandler(readGiftCard, clock, "admin/gift-card-use.mustache"));
            javalinConfig.routes.get("/gift-cards/{id}/restore", new GetAdminGiftCardHandler(readGiftCard, clock, "admin/gift-card-restore.mustache"));
            javalinConfig.routes.get("/gift-cards/{id}/journal", new GetAdminGiftCardHandler(readGiftCard, clock, "admin/gift-card-journal.mustache"));
            javalinConfig.routes.get("/gift-cards/{id}/orders", new GetAdminGiftCardHandler(readGiftCard, clock, "admin/gift-card-orders.mustache"));
            javalinConfig.routes.get("/gift-cards/{id}/recipient", new GetAdminGiftCardHandler(readGiftCard, clock, "admin/gift-card-recipient.mustache"));
            javalinConfig.routes.post(
                "/gift-cards/{id}/void",
                new VoidGiftCardHandler(voidGiftCard)
            );
            javalinConfig.routes.post(
                "/gift-cards/{id}/restore",
                new RestoreGiftCardBalanceHandler(restoreGiftCardBalance)
            );
            javalinConfig.routes.post(
                "/gift-cards/{id}/event",
                new SpendGiftCardAtEventHandler(spendGiftCardAtEvent)
            );
            javalinConfig.routes.get("/videos/{id}", new GetVideoHandler(downloadVideoRange));
            javalinConfig.routes.get("/collections", new GetAdminCollectionsHandler(readCollections));
            javalinConfig.routes.post("/collections", new CreateCollectionHandler(createCollection));
            javalinConfig.routes.get("/collections/new", new GetAdminNewCollectionHandler(clock));
            javalinConfig.routes.get("/collections/{id}/edit/{section}", new GetAdminCollectionHandler(readCollection));
            javalinConfig.routes.get("/collections/{id}", new GetAdminCollectionHandler(readCollection));
            javalinConfig.routes.patch("/collections/{id}", new UpdateCollectionHandler(updateCollection));
            javalinConfig.routes.delete("/collections/{id}", new DeleteCollectionHandler(deleteCollection));
            javalinConfig.routes.get("/collections/{id}/jewels", new GetAdminCollectionJewelsHandler(readCollectionJewelChoices));
            javalinConfig.routes.patch("/collections/{id}/jewels", new UpdateJewelsOfCollectionHandler(updateJewelsOfCollection));
            javalinConfig.routes.post("/collections/{id}/media", new UploadCollectionMediaHandler(uploadCollectionMedia));
            javalinConfig.routes.post("/collections/{id}/publish", new PublishCollectionHandler(publishCollection));
            javalinConfig.routes.post("/collections/{id}/archive", new ArchiveCollectionHandler(archiveCollection));
            javalinConfig.routes.get(
                "/collaborators",
                new GetAdminCollaboratorsHandler(readCollaborators)
            );
            javalinConfig.routes.post(
                "/collaborators",
                new CreateCollaboratorHandler(createCollaborator)
            );
            // Avant « /collaborators/{id} » : « options » ne doit pas être pris pour un identifiant.
            javalinConfig.routes.get(
                "/collaborators/options",
                new GetAdminCollaboratorOptionsHandler(readCollaborators)
            );
            javalinConfig.routes.get("/collaborators/new", new GetAdminFormHandler("admin/collaborator-new.mustache", "Nouveau collaborateur"));
            javalinConfig.routes.get("/collaborators/{id}/edit/{section}", new GetAdminCollaboratorHandler(readCollaborator));
            javalinConfig.routes.get(
                "/collaborators/{id}",
                new GetAdminCollaboratorHandler(readCollaborator)
            );
            javalinConfig.routes.patch(
                "/collaborators/{id}",
                new UpdateCollaboratorHandler(updateCollaborator)
            );
            javalinConfig.routes.patch(
                "/collaborators/{id}/defaults",
                new UpdateDefaultsOfCollaboratorHandler(updateDefaultsOfCollaborator)
            );
            javalinConfig.routes.patch(
                "/collaborators/{id}/contact",
                new UpdateContactOfCollaboratorHandler(updateContactOfCollaborator)
            );
            javalinConfig.routes.get(
                "/collaborators/{id}/events",
                new GetAdminCollaboratorEventsHandler(readCollaboratorEvents, clock)
            );
            javalinConfig.routes.post(
                "/collaborators/{id}/stripe-account/invite",
                new InviteCollaboratorToStripeHandler(inviteCollaboratorToStripe)
            );
            javalinConfig.routes.get(
                "/collaborators/{id}/stripe-account",
                new GetAdminStripeAccountOfCollaboratorHandler(readStripeAccountOfCollaborator, baseUrl, clock)
            );
            javalinConfig.routes.patch(
                "/collaborators/{id}/stripe-account",
                new UpdateStripeAccountOfCollaboratorHandler(updateStripeAccountOfCollaborator)
            );
            javalinConfig.routes.post(
                "/collaborators/{id}/image",
                new AddImageToCollaboratorHandler(addImageToCollaborator)
            );
            javalinConfig.routes.post(
                "/collaborators/{id}/archive",
                new ArchiveCollaboratorHandler(archiveCollaborator)
            );
            javalinConfig.routes.get(
                "/events",
                new GetAdminEventsHandler(readEvents, clock)
            );
            javalinConfig.routes.post(
                "/events",
                new CreateEventHandler(createEvent)
            );
            javalinConfig.routes.get("/page-videos/{page}", new GetAdminPageVideoHandler(readPageVideo, "admin/page-video.mustache"));
            javalinConfig.routes.get("/page-videos/{page}/add", new GetAdminPageVideoHandler(readPageVideo, "admin/page-video-add.mustache"));
            javalinConfig.routes.get("/page-videos/{page}/video", new GetAdminPageVideoHandler(readPageVideo, "admin/page-video-video.mustache"));
            javalinConfig.routes.get("/page-videos/{page}/poster", new GetAdminPageVideoHandler(readPageVideo, "admin/page-video-poster.mustache"));
            javalinConfig.routes.post("/page-videos/{page}", new UploadPageVideoHandler(uploadPageVideo));
            javalinConfig.routes.delete("/page-videos/{page}", new DeletePageVideoHandler(removePageVideo));
            // Avant « /events/{id} » : « new » ne doit pas être pris pour un identifiant.
            javalinConfig.routes.get(
                "/events/activities.csv",
                new GetEventActivityAmountsCsvHandler(readEventActivityAmounts)
            );
            javalinConfig.routes.get(
                "/events/new",
                new GetAdminEventFormHandler(readCollaborators)
            );
            javalinConfig.routes.get("/events/export", new GetAdminFormHandler("admin/event-export.mustache", "Reversements du mois"));
            javalinConfig.routes.get("/events/{id}/edit/{section}", new GetAdminEventEditHandler(readEvent, clock));
            javalinConfig.routes.get("/events/{id}/attendance", new GetAdminEventBookingsHandler(readEventBookings, clock, "event-attendance"));
            javalinConfig.routes.get("/events/{id}/bookings/{bookingId}", new GetAdminEventBookingsHandler(readEventBookings, clock, "event-booking"));
            javalinConfig.routes.get(
                "/events/{id}",
                new GetAdminEventHandler(readEvent, clock)
            );
            javalinConfig.routes.get(
                "/events/{id}/bookings",
                new GetAdminEventBookingsHandler(readEventBookings, clock, "event-bookings")
            );
            javalinConfig.routes.get(
                "/events/{id}/waitlist",
                new GetAdminEventWaitlistHandler(readEventWaitlist)
            );
            javalinConfig.routes.patch(
                "/events/{id}",
                new UpdateEventHandler(updateEvent)
            );
            javalinConfig.routes.post(
                "/events/{id}/cancel",
                new CancelEventHandler(cancelEvent)
            );
            javalinConfig.routes.get(
                "/events/{id}/payout",
                new GetAdminEventPayoutHandler(readEventPayout)
            );
            javalinConfig.routes.post(
                "/events/{id}/payout",
                new PayEventCollaboratorHandler(payEventCollaborator)
            );
            javalinConfig.routes.post(
                "/events/{id}/bookings/{bookingId}/cancel",
                new CancelEventBookingByAdminHandler(cancelEventBookingByAdmin)
            );
            javalinConfig.routes.post(
                "/events/{id}/bookings/{bookingId}/refund",
                new RefundEventBookingHandler(refundEventBooking)
            );
            javalinConfig.routes.post(
                "/events/{id}/waitlist/remind",
                new RemindEventWaitlistHandler(remindEventWaitlist)
            );
            javalinConfig.routes.post(
                "/events/{id}/bookings/{bookingId}/attended",
                new MarkEventBookingAttendedHandler(markEventBookingAttended)
            );
            javalinConfig.routes.post(
                "/events/{id}/bookings/{bookingId}/no-show",
                new MarkEventBookingNoShowHandler(markEventBookingNoShow)
            );
            javalinConfig.routes.post(
                "/events/{id}/attended",
                new MarkAllEventBookingsAttendedHandler(markAllEventBookingsAttended)
            );
        });
        admin.start();
    }
}
