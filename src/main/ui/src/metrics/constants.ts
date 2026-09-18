import { colorMapForKeys } from "../theme/chartTheme";

export const TX_TYPES = ["NEW_ORDER", "PAYMENT", "ORDER_STATUS", "STOCK_LEVEL", "DELIVERY", "DELIVERY_BG"] as const;

export const TX_LABELS: Record<string, string> = {
  NEW_ORDER: "New Order",
  PAYMENT: "Payment",
  ORDER_STATUS: "Order Status",
  STOCK_LEVEL: "Stock Level",
  DELIVERY: "Delivery",
  DELIVERY_BG: "Delivery BG",
};

export const TX_COLORS: Record<string, string> = colorMapForKeys(TX_TYPES);
