// StoreHelper: asks the Microsoft Store what the person owns and opens the Store's own purchase window.
//   StoreHelper state                 -> {"ok":true,"premium":"lifetime|yearly|","prices":{...},"err":""}
//   StoreHelper buy <productId> <hwnd> -> {"ok":true,"status":"Succeeded|AlreadyPurchased|NotPurchased|NetworkError|ServerError","msg":"..."}
// Product IDs (set in Partner Center > Add-ons): journal_lifetime_unlock (durable) and journal_yearly_premium (subscription).
using System.Text.Json;
using Windows.Services.Store;

const string LIFETIME = "journal_lifetime_unlock", YEARLY = "journal_yearly_premium";

static string J(object o) => JsonSerializer.Serialize(o);

try
{
    var cmd = args.Length > 0 ? args[0] : "state";
    var ctx = StoreContext.GetDefault();
    // A desktop (Win32) app must tell Windows which window owns the Store dialogs.
    if (args.Length > 2 && long.TryParse(args[2], out var h) && h != 0)
        WinRT.Interop.InitializeWithWindow.Initialize(ctx, (IntPtr)h);

    if (cmd == "state")
    {
        string premium = "";
        string err = "";
        bool checkedOk = false;
        try
        {
            var lic = await ctx.GetAppLicenseAsync();
            checkedOk = lic != null;
            if (lic != null)
            {
                foreach (var kv in lic.AddOnLicenses)
                {
                    var l = kv.Value;
                    if (!l.IsActive) continue;
                    if (l.InAppOfferToken == LIFETIME) { premium = "lifetime"; break; }
                    if (l.InAppOfferToken == YEARLY && premium == "") premium = "yearly";
                }
            }
        }
        catch (Exception e) { err = "Could not read your Microsoft Store purchases: " + e.Message; }

        var prices = new Dictionary<string, string>();
        try
        {
            var res = await ctx.GetAssociatedStoreProductsAsync(new[] { "Durable" });
            if (res.ExtendedError == null)
            {
                foreach (var kv in res.Products)
                {
                    var p = kv.Value;
                    if (p.InAppOfferToken == LIFETIME) prices["lifetime"] = p.Price.FormattedPrice;
                    else if (p.InAppOfferToken == YEARLY)
                    {
                        var sku = p.Skus.FirstOrDefault(s => s.IsSubscription && s.SubscriptionInfo != null
                                    && s.SubscriptionInfo.BillingPeriodUnit == StoreDurationUnit.Year) ?? p.Skus.FirstOrDefault();
                        prices["yearly"] = (sku != null ? sku.Price.FormattedPrice : p.Price.FormattedPrice);
                    }
                }
            }
        }
        catch (Exception) { /* prices are optional */ }

        Console.WriteLine(J(new Dictionary<string, object> { ["ok"] = true, ["premium"] = premium, ["prices"] = prices, ["checked"] = checkedOk, ["err"] = err }));
        return 0;
    }

    if (cmd == "buy" && args.Length > 1)
    {
        var id = args[1];
        var res = await ctx.GetAssociatedStoreProductsAsync(new[] { "Durable" });
        StoreProduct prod = null;
        foreach (var kv in res.Products) if (kv.Value.InAppOfferToken == id) prod = kv.Value;
        if (prod == null)
        {
            Console.WriteLine(J(new { ok = false, status = "NotFound", msg = "This purchase is not available in the Microsoft Store yet." }));
            return 0;
        }
        StorePurchaseResult pr;
        if (id == YEARLY)
        {
            var sku = prod.Skus.FirstOrDefault(s => s.IsSubscription && s.SubscriptionInfo != null
                        && s.SubscriptionInfo.BillingPeriodUnit == StoreDurationUnit.Year) ?? prod.Skus.FirstOrDefault(s => s.IsSubscription);
            pr = sku != null ? await sku.RequestPurchaseAsync() : await prod.RequestPurchaseAsync();
        }
        else pr = await prod.RequestPurchaseAsync();
        string st = pr.Status.ToString();
        string msg = pr.Status switch
        {
            StorePurchaseStatus.Succeeded => "Thank you! Your purchase is complete.",
            StorePurchaseStatus.AlreadyPurchased => "You already own this.",
            StorePurchaseStatus.NotPurchased => "The purchase was cancelled.",
            StorePurchaseStatus.NetworkError => "No internet connection. Please try again.",
            _ => "The Microsoft Store could not complete the purchase. Please try again."
        };
        Console.WriteLine(J(new { ok = true, status = st, msg }));
        return 0;
    }

    Console.WriteLine(J(new { ok = false, err = "Unknown command" }));
    return 0;
}
catch (Exception e)
{
    Console.WriteLine(J(new { ok = false, err = e.Message }));
    return 0;
}
