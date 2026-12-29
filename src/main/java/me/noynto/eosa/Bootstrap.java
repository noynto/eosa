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
import me.noynto.eosa.task.AnnounceWorkshopBookingOpeningsTask;
import me.noynto.eosa.task.CreateDefaultAdministratorIdentityTask;
import me.noynto.eosa.task.ExpirePendingWorkshopBookingsTask;
import me.noynto.eosa.task.PurgeWorkshopPersonalDataTask;
import me.noynto.eosa.task.RetryWorkshopEmailsTask;
import me.noynto.eosa.task.SendTestEmailTask;
import me.noynto.eosa.task.PurgeOrderPersonalDataTask;
import me.noynto.eosa.task.SettleGiftCardsTask;
import me.noynto.eosa.task.SettleOrdersTask;
import me.noynto.eosa.task.TrackOrderShipmentsTask;
import me.noynto.eosa.task.SendWorkshopRemindersTask;
import me.noynto.eosa.workshop.WorkshopBookingProvider;
import me.noynto.eosa.workshop.WorkshopSession;
import me.noynto.eosa.workshop.WorkshopSessionProvider;
import me.noynto.eosa.giftcard.GiftCardProvider;
import me.noynto.eosa.promo.PromoCodeProvider;
import me.noynto.eosa.workshop.WorkshopVenueProvider;
import me.noynto.eosa.workshop.WorkshopWaitlistEntryProvider;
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
        WorkshopVenueProvider workshopVenueProvider = jdbcConfiguration.workshopVenues();
        PromoCodeProvider promoCodeProvider = jdbcConfiguration.promoCodes();
        GiftCardProvider giftCardProvider = jdbcConfiguration.giftCards();
        WorkshopSessionProvider workshopSessionProvider = jdbcConfiguration.workshopSessions();
        WorkshopBookingProvider workshopBookingProvider = jdbcConfiguration.workshopBookings();
        WorkshopWaitlistEntryProvider workshopWaitlistEntryProvider = jdbcConfiguration.workshopWaitlistEntries();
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
        ReadSitemap readSitemap =new ReadSitemap(jewelProvider, workshopSessionProvider, clock);
        ReadJewel readJewel = new ReadJewel(jewelProvider);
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
        ReadMetalColors readMetalColors = new ReadMetalColors(
            metalColorProvider
        );
        CreateCharm createCharm = new CreateCharm(charmProvider);
        AddImageToCharm addImageToCharm = new AddImageToCharm(
            charmProvider,
            imageProvider
        );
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
        SpendGiftCardAtWorkshop spendGiftCardAtWorkshop = new SpendGiftCardAtWorkshop(giftCardProvider, clock);
        CreateWorkshopVenue createWorkshopVenue = new CreateWorkshopVenue(workshopVenueProvider);
        ReadWorkshopVenues readWorkshopVenues = new ReadWorkshopVenues(workshopVenueProvider);
        ReadWorkshopVenue readWorkshopVenue = new ReadWorkshopVenue(workshopVenueProvider);
        UpdateWorkshopVenue updateWorkshopVenue = new UpdateWorkshopVenue(workshopVenueProvider);
        UpdateDefaultsOfWorkshopVenue updateDefaultsOfWorkshopVenue =
            new UpdateDefaultsOfWorkshopVenue(workshopVenueProvider);
        UpdateStripeAccountOfWorkshopVenue updateStripeAccountOfWorkshopVenue =
            new UpdateStripeAccountOfWorkshopVenue(workshopVenueProvider);
        ReadStripeAccountOfWorkshopVenue readStripeAccountOfWorkshopVenue =
            new ReadStripeAccountOfWorkshopVenue(workshopVenueProvider, stripeFetchedConnectedAccounts);
        AddImageToWorkshopVenue addImageToWorkshopVenue = new AddImageToWorkshopVenue(
            workshopVenueProvider,
            imageProvider
        );
        ReadOrders readOrders = new ReadOrders(orderProvider, clock);
        ReadDashboardTodo readDashboardTodo = new ReadDashboardTodo(orderProvider, clock);
        ReadDashboardAlerts readDashboardAlerts = new ReadDashboardAlerts(orderProvider, giftCardProvider, clock);
        ReadDashboardMonth readDashboardMonth = new ReadDashboardMonth(orderProvider, clock);
        ReadDashboardLatestOrders readDashboardLatestOrders = new ReadDashboardLatestOrders(orderProvider);
        ReadDashboardWorkshops readDashboardWorkshops = new ReadDashboardWorkshops(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            clock
        );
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
        ArchiveWorkshopVenue archiveWorkshopVenue = new ArchiveWorkshopVenue(workshopVenueProvider);
        ReadWorkshopSessions readWorkshopSessions = new ReadWorkshopSessions(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            clock
        );
        ReadWorkshopsPage readWorkshopsPage = new ReadWorkshopsPage(workshopSessionProvider, pageVideoProvider, clock);
        ReadPageVideo readPageVideo = new ReadPageVideo(pageVideoProvider);
        UploadPageVideo uploadPageVideo = new UploadPageVideo(pageVideoProvider, videoProvider, imageProvider);
        RemovePageVideo removePageVideo = new RemovePageVideo(pageVideoProvider, videoProvider, imageProvider);
        ReadUpcomingWorkshopSessionIds readUpcomingWorkshopSessionIds = new ReadUpcomingWorkshopSessionIds(
            workshopSessionProvider,
            clock
        );
        JoinWorkshopWaitlist joinWorkshopWaitlist = new JoinWorkshopWaitlist(
            workshopSessionProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            clock
        );
        LeaveWorkshopWaitlist leaveWorkshopWaitlist = new LeaveWorkshopWaitlist(workshopWaitlistEntryProvider, clock);
        ReadWorkshopWaitlistEntry readWorkshopWaitlistEntry = new ReadWorkshopWaitlistEntry(
            workshopWaitlistEntryProvider,
            workshopSessionProvider,
            workshopVenueProvider
        );
        ReadWorkshopWaitlist readWorkshopWaitlist = new ReadWorkshopWaitlist(workshopWaitlistEntryProvider);
        ReadWorkshopSession readWorkshopSession = new ReadWorkshopSession(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            clock
        );
        ReadWorkshopPayout readWorkshopPayout = new ReadWorkshopPayout(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            stripeFetchedConnectedAccounts,
            clock
        );
        PayWorkshopCollaborator payWorkshopCollaborator = new PayWorkshopCollaborator(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            stripeFetchedTransfers,
            clock
        );
        QuoteWorkshopBooking quoteWorkshopBooking = new QuoteWorkshopBooking(
            workshopSessionProvider,
            workshopBookingProvider,
            giftCardProvider,
            clock
        );
        CreateWorkshopSession createWorkshopSession = new CreateWorkshopSession(
            workshopVenueProvider,
            workshopSessionProvider,
            clock
        );
        UpdateWorkshopSession updateWorkshopSession = new UpdateWorkshopSession(
            workshopVenueProvider,
            workshopSessionProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        CancelWorkshopSession cancelWorkshopSession = new CancelWorkshopSession(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ReadWorkshopActivityAmounts readWorkshopActivityAmounts =
            new ReadWorkshopActivityAmounts(workshopSessionProvider, workshopVenueProvider, workshopBookingProvider, clock);
        RefundWorkshopBooking refundWorkshopBooking = new RefundWorkshopBooking(workshopBookingProvider, clock);
        CancelWorkshopBookingByAdmin cancelWorkshopBookingByAdmin = new CancelWorkshopBookingByAdmin(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider,
            workshopWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        RemindWorkshopWaitlist remindWorkshopWaitlist = new RemindWorkshopWaitlist(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        CancelWorkshopBookingByParticipant cancelWorkshopBookingByParticipant = new CancelWorkshopBookingByParticipant(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider,
            workshopWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );

        SendTestEmail sendTestEmail = new SendTestEmail(mailProvider);
        RequestWorkshopBooking requestWorkshopBooking = new RequestWorkshopBooking(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            giftCardProvider,
            stripeFetchedCheckouts,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ReadWorkshopBooking readWorkshopBooking = new ReadWorkshopBooking(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider
        );
        ReadWorkshopBookings readWorkshopBookings = new ReadWorkshopBookings(workshopBookingProvider, workshopSessionProvider);
        ConfirmWorkshopBookingPayment confirmWorkshopBookingPayment = new ConfirmWorkshopBookingPayment(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider,
            workshopWaitlistEntryProvider,
            giftCardProvider,
            stripeFetchedCheckouts,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ConfirmFreeWorkshopBooking confirmFreeWorkshopBooking = new ConfirmFreeWorkshopBooking(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider,
            workshopWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        ExpirePendingWorkshopBookings expirePendingWorkshopBookings = new ExpirePendingWorkshopBookings(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider,
            workshopWaitlistEntryProvider,
            giftCardProvider,
            stripeFetchedCheckouts,
            stripeFetchedRefunds,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        MarkWorkshopBookingAttended markWorkshopBookingAttended =
            new MarkWorkshopBookingAttended(workshopBookingProvider, workshopSessionProvider, clock);
        MarkWorkshopBookingNoShow markWorkshopBookingNoShow =
            new MarkWorkshopBookingNoShow(workshopBookingProvider, workshopSessionProvider, clock);
        MarkAllWorkshopBookingsAttended markAllWorkshopBookingsAttended =
            new MarkAllWorkshopBookingsAttended(workshopBookingProvider, workshopSessionProvider, clock);
        PurgeWorkshopPersonalData purgeWorkshopPersonalData = new PurgeWorkshopPersonalData(
            workshopSessionProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            clock
        );
        AnnounceWorkshopBookingOpenings announceWorkshopBookingOpenings = new AnnounceWorkshopBookingOpenings(
            workshopSessionProvider,
            workshopVenueProvider,
            workshopBookingProvider,
            workshopWaitlistEntryProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        SendWorkshopReminders sendWorkshopReminders = new SendWorkshopReminders(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider,
            mailProvider,
            clock,
            properties.publicBaseUrl()
        );
        RetryWorkshopEmails retryWorkshopEmails = new RetryWorkshopEmails(
            workshopBookingProvider,
            workshopSessionProvider,
            workshopVenueProvider,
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
        if (ExpirePendingWorkshopBookingsTask.activate()) {
            oneShotTasksSucceeded &= new ExpirePendingWorkshopBookingsTask(expirePendingWorkshopBookings).task();
            ranOneShotTask = true;
        }
        if (PurgeWorkshopPersonalDataTask.activate()) {
            oneShotTasksSucceeded &= new PurgeWorkshopPersonalDataTask(purgeWorkshopPersonalData).task();
            ranOneShotTask = true;
        }
        if (AnnounceWorkshopBookingOpeningsTask.activate()) {
            oneShotTasksSucceeded &= new AnnounceWorkshopBookingOpeningsTask(announceWorkshopBookingOpenings).task();
            ranOneShotTask = true;
        }
        if (SendWorkshopRemindersTask.activate()) {
            oneShotTasksSucceeded &= new SendWorkshopRemindersTask(sendWorkshopReminders).task();
            ranOneShotTask = true;
        }
        if (RetryWorkshopEmailsTask.activate()) {
            oneShotTasksSucceeded &= new RetryWorkshopEmailsTask(retryWorkshopEmails).task();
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
                            "Disallow: /workshops/bookings/\n" +
                            "Disallow: /workshops/waitlist/\n" +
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
                model.put("bookingOpeningDays", WorkshopSession.BOOKING_OPENING_DAYS);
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
            javalinConfig.routes.get(
                "/workshops/sessions/{id}",
                new GetWorkshopSessionHandler(readWorkshopSession, clock, baseUrl)
            );
            // 5 demandes (réservation ou liste d'attente) par heure et par adresse IP.
            RequestRateLimiter workshopRequestRateLimiter = new RequestRateLimiter(5, Duration.ofHours(1), clock);
            javalinConfig.routes.post(
                "/workshops/sessions/{id}/bookings",
                new PostWorkshopBookingHandler(requestWorkshopBooking, workshopRequestRateLimiter, baseUrl)
            );
            javalinConfig.routes.post(
                "/workshops/sessions/{id}/waitlist",
                new PostWorkshopWaitlistHandler(joinWorkshopWaitlist, workshopRequestRateLimiter, baseUrl)
            );
            javalinConfig.routes.get(
                "/workshops/waitlist/{token}/leave",
                new GetWorkshopWaitlistLeaveHandler(readWorkshopWaitlistEntry, baseUrl)
            );
            javalinConfig.routes.post(
                "/workshops/waitlist/{token}/leave",
                new PostWorkshopWaitlistLeaveHandler(leaveWorkshopWaitlist)
            );
            javalinConfig.routes.get(
                "/workshops/bookings/{token}",
                new GetWorkshopBookingHandler(readWorkshopBooking, clock, baseUrl)
            );
            javalinConfig.routes.post(
                "/workshops/bookings/{token}/confirm",
                new PostWorkshopBookingConfirmHandler(confirmFreeWorkshopBooking)
            );
            javalinConfig.routes.get(
                "/workshops/bookings/{token}/paid",
                new GetWorkshopBookingPaidHandler(confirmWorkshopBookingPayment)
            );
            javalinConfig.routes.get(
                "/workshops/bookings/{token}/cancel",
                new GetWorkshopBookingCancelHandler(readWorkshopBooking, clock, baseUrl)
            );
            javalinConfig.routes.post(
                "/workshops/bookings/{token}/cancel",
                new PostWorkshopBookingCancelHandler(cancelWorkshopBookingByParticipant)
            );
            javalinConfig.routes.get(
                "/workshops",
                new GetWorkshopsHandler(readWorkshopsPage, baseUrl)
            );
            javalinConfig.routes.get(
                "/workshops/upcoming",
                new GetUpcomingWorkshopsHandler(readUpcomingWorkshopSessionIds)
            );
            // Le devis sans code n'est pas limité ; chaque essai de code compte, avec le compteur des cartes cadeau du panier.
            // Un code de 12 caractères aléatoires n'est pas devinable ; la limite empêche d'essayer.
            RequestRateLimiter cartGiftCardRateLimiter = new RequestRateLimiter(10, Duration.ofHours(1), clock);
            javalinConfig.routes.get(
                "/workshops/sessions/{id}/quote",
                new GetWorkshopBookingQuoteHandler(quoteWorkshopBooking, cartGiftCardRateLimiter)
            );
            javalinConfig.routes.get(
                "/workshops/sessions/{id}/card",
                new GetWorkshopSessionCardHandler(readWorkshopSession, clock)
            );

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
                model.put("bookingOpeningDays", WorkshopSession.BOOKING_OPENING_DAYS);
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
            // Les blocs du tableau de bord, chargés par htmx : un cas d'usage par bloc.
            javalinConfig.routes.get("/dashboard/alerts", new GetAdminDashboardAlertsHandler(readDashboardAlerts));
            javalinConfig.routes.get("/dashboard/todo", new GetAdminDashboardTodoHandler(readDashboardTodo));
            javalinConfig.routes.get("/dashboard/month", new GetAdminDashboardMonthHandler(readDashboardMonth));
            javalinConfig.routes.get("/dashboard/orders", new GetAdminDashboardOrdersHandler(readDashboardLatestOrders));
            javalinConfig.routes.get(
                "/dashboard/workshops",
                new GetAdminDashboardWorkshopsHandler(readDashboardWorkshops, clock)
            );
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
                new GetAdminJewelsHandler(readJewelIds)
            );
            javalinConfig.routes.post(
                "/jewels",
                new CreateJewelHandler(createJewel)
            );
            javalinConfig.routes.get(
                "/jewels/{id}",
                new GetAdminJewelHandler(readJewel)
            );
            javalinConfig.routes.get(
                "/jewels/{id}/row",
                new GetAdminJewelRowHandler(readJewel)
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
            javalinConfig.routes.get(
                "/promo-codes/{id}",
                new GetAdminPromoCodeHandler(readPromoCode, clock)
            );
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
            javalinConfig.routes.get(
                "/gift-cards/{id}",
                new GetAdminGiftCardHandler(readGiftCard, clock)
            );
            javalinConfig.routes.post(
                "/gift-cards/{id}/void",
                new VoidGiftCardHandler(voidGiftCard)
            );
            javalinConfig.routes.post(
                "/gift-cards/{id}/restore",
                new RestoreGiftCardBalanceHandler(restoreGiftCardBalance)
            );
            javalinConfig.routes.post(
                "/gift-cards/{id}/workshop",
                new SpendGiftCardAtWorkshopHandler(spendGiftCardAtWorkshop)
            );
            javalinConfig.routes.get("/videos/{id}", new GetVideoHandler(downloadVideoRange));
            javalinConfig.routes.get("/collections", new GetAdminCollectionsHandler(readCollections, clock));
            javalinConfig.routes.post("/collections", new CreateCollectionHandler(createCollection));
            javalinConfig.routes.get("/collections/{id}", new GetAdminCollectionHandler(readCollection));
            javalinConfig.routes.patch("/collections/{id}", new UpdateCollectionHandler(updateCollection));
            javalinConfig.routes.delete("/collections/{id}", new DeleteCollectionHandler(deleteCollection));
            javalinConfig.routes.get("/collections/{id}/jewels", new GetAdminCollectionJewelsHandler(readCollectionJewelChoices));
            javalinConfig.routes.patch("/collections/{id}/jewels", new UpdateJewelsOfCollectionHandler(updateJewelsOfCollection));
            javalinConfig.routes.post("/collections/{id}/media", new UploadCollectionMediaHandler(uploadCollectionMedia));
            javalinConfig.routes.post("/collections/{id}/publish", new PublishCollectionHandler(publishCollection));
            javalinConfig.routes.post("/collections/{id}/archive", new ArchiveCollectionHandler(archiveCollection));
            javalinConfig.routes.get(
                "/workshop-venues",
                new GetAdminWorkshopVenuesHandler(readWorkshopVenues)
            );
            javalinConfig.routes.post(
                "/workshop-venues",
                new CreateWorkshopVenueHandler(createWorkshopVenue)
            );
            // Avant « /workshop-venues/{id} » : « options » ne doit pas être pris pour un identifiant.
            javalinConfig.routes.get(
                "/workshop-venues/options",
                new GetAdminWorkshopVenueOptionsHandler(readWorkshopVenues)
            );
            javalinConfig.routes.get(
                "/workshop-venues/{id}",
                new GetAdminWorkshopVenueHandler(readWorkshopVenue)
            );
            javalinConfig.routes.patch(
                "/workshop-venues/{id}",
                new UpdateWorkshopVenueHandler(updateWorkshopVenue)
            );
            javalinConfig.routes.patch(
                "/workshop-venues/{id}/defaults",
                new UpdateDefaultsOfWorkshopVenueHandler(updateDefaultsOfWorkshopVenue)
            );
            javalinConfig.routes.get(
                "/workshop-venues/{id}/stripe-account",
                new GetAdminStripeAccountOfWorkshopVenueHandler(readStripeAccountOfWorkshopVenue)
            );
            javalinConfig.routes.patch(
                "/workshop-venues/{id}/stripe-account",
                new UpdateStripeAccountOfWorkshopVenueHandler(updateStripeAccountOfWorkshopVenue)
            );
            javalinConfig.routes.post(
                "/workshop-venues/{id}/image",
                new AddImageToWorkshopVenueHandler(addImageToWorkshopVenue)
            );
            javalinConfig.routes.post(
                "/workshop-venues/{id}/archive",
                new ArchiveWorkshopVenueHandler(archiveWorkshopVenue)
            );
            javalinConfig.routes.get(
                "/workshops",
                new GetAdminWorkshopSessionsHandler(readWorkshopSessions, clock)
            );
            javalinConfig.routes.post(
                "/workshops",
                new CreateWorkshopSessionHandler(createWorkshopSession)
            );
            javalinConfig.routes.get("/page-videos/{page}", new GetAdminPageVideoHandler(readPageVideo));
            javalinConfig.routes.post("/page-videos/{page}", new UploadPageVideoHandler(uploadPageVideo));
            javalinConfig.routes.delete("/page-videos/{page}", new DeletePageVideoHandler(removePageVideo));
            // Avant « /workshops/{id} » : « new » ne doit pas être pris pour un identifiant.
            javalinConfig.routes.get(
                "/workshops/activities.csv",
                new GetWorkshopActivityAmountsCsvHandler(readWorkshopActivityAmounts)
            );
            javalinConfig.routes.get(
                "/workshops/new",
                new GetAdminWorkshopFormHandler(readWorkshopVenues)
            );
            javalinConfig.routes.get(
                "/workshops/{id}",
                new GetAdminWorkshopSessionHandler(readWorkshopSession, clock)
            );
            javalinConfig.routes.get(
                "/workshops/{id}/bookings",
                new GetAdminWorkshopBookingsHandler(readWorkshopBookings, clock)
            );
            javalinConfig.routes.get(
                "/workshops/{id}/waitlist",
                new GetAdminWorkshopWaitlistHandler(readWorkshopWaitlist)
            );
            javalinConfig.routes.patch(
                "/workshops/{id}",
                new UpdateWorkshopSessionHandler(updateWorkshopSession)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/cancel",
                new CancelWorkshopSessionHandler(cancelWorkshopSession)
            );
            javalinConfig.routes.get(
                "/workshops/{id}/payout",
                new GetAdminWorkshopPayoutHandler(readWorkshopPayout)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/payout",
                new PayWorkshopCollaboratorHandler(payWorkshopCollaborator)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/bookings/{bookingId}/cancel",
                new CancelWorkshopBookingByAdminHandler(cancelWorkshopBookingByAdmin)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/bookings/{bookingId}/refund",
                new RefundWorkshopBookingHandler(refundWorkshopBooking)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/waitlist/remind",
                new RemindWorkshopWaitlistHandler(remindWorkshopWaitlist)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/bookings/{bookingId}/attended",
                new MarkWorkshopBookingAttendedHandler(markWorkshopBookingAttended)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/bookings/{bookingId}/no-show",
                new MarkWorkshopBookingNoShowHandler(markWorkshopBookingNoShow)
            );
            javalinConfig.routes.post(
                "/workshops/{id}/attended",
                new MarkAllWorkshopBookingsAttendedHandler(markAllWorkshopBookingsAttended)
            );
        });
        admin.start();
    }
}
