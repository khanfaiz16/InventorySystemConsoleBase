package inventory;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class InventorySystem implements Serializable {
	private static final long serialVersionUID = 1L;

	// Represents a single inventory item
	public static class Item implements Serializable {
		private static final long serialVersionUID = 1L;
		private final String id; // unique item id
		private String name;
		private String category;
		private int quantity;
		private double price; // price per unit (INR)
		private String supplier;
		private final long entryTimestamp;

		public Item(String id, String name, String category, int quantity, double price, String supplier) {
			this.id = id;
			this.name = name;
			this.category = category;
			this.quantity = Math.max(0, quantity);
			this.price = Math.max(0.0, price);
			this.supplier = supplier;
			this.entryTimestamp = System.currentTimeMillis();
		}

		// Getters & setters
		public String getId() {
			return id;
		}

		public String getName() {
			return name;
		}

		public String getCategory() {
			return category;
		}

		public int getQuantity() {
			return quantity;
		}

		public double getPrice() {
			return price;
		}

		public String getSupplier() {
			return supplier;
		}

		public long getEntryTimestamp() {
			return entryTimestamp;
		}

		public void setName(String name) {
			this.name = name;
		}

		public void setCategory(String category) {
			this.category = category;
		}

		public void setQuantity(int quantity) {
			this.quantity = Math.max(0, quantity);
		}

		public void setPrice(double price) {
			this.price = Math.max(0.0, price);
		}

		public void setSupplier(String supplier) {
			this.supplier = supplier;
		}

		@Override
		public String toString() {
			SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
			return String.format("ID:%s | %s | Cat:%s | Qty:%d | ₹%.2f | Supplier:%s | Added:%s", id, name, category,
					quantity, price, supplier, sdf.format(new Date(entryTimestamp)));
		}
	}

	// Represents a sales transaction (one or more items sold together)
	public static class SalesRecord implements Serializable {
		private static final long serialVersionUID = 1L;
		private final String invoiceId;
		private final List<SoldLine> lines;
		private final long timestamp;
		private final double totalAmount;

		public SalesRecord(String invoiceId, List<SoldLine> lines) {
			this.invoiceId = invoiceId;
			this.lines = new ArrayList<>(lines);
			this.timestamp = System.currentTimeMillis();
			double t = 0.0;
			for (SoldLine l : lines)
				t += l.getAmount();
			this.totalAmount = t;
		}

		public String getInvoiceId() {
			return invoiceId;
		}

		public List<SoldLine> getLines() {
			return Collections.unmodifiableList(lines);
		}

		public long getTimestamp() {
			return timestamp;
		}

		public double getTotalAmount() {
			return totalAmount;
		}

		@Override
		public String toString() {
			SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
			return String.format("Invoice:%s | Time:%s | Total:₹%.2f | Items:%d", invoiceId,
					sdf.format(new Date(timestamp)), totalAmount, lines.size());
		}
	}

	// Single sold item line in a SalesRecord
	public static class SoldLine implements Serializable {
		private static final long serialVersionUID = 1L;
		private final String itemId;
		private final String itemName;
		private final int qty;
		private final double unitPrice;

		public SoldLine(String itemId, String itemName, int qty, double unitPrice) {
			this.itemId = itemId;
			this.itemName = itemName;
			this.qty = qty;
			this.unitPrice = unitPrice;
		}

		public String getItemId() {
			return itemId;
		}

		public String getItemName() {
			return itemName;
		}

		public int getQty() {
			return qty;
		}

		public double getUnitPrice() {
			return unitPrice;
		}

		public double getAmount() {
			return unitPrice * qty;
		}

		@Override
		public String toString() {
			return String.format("%s (%s) x%d @₹%.2f = ₹%.2f", itemName, itemId, qty, unitPrice, getAmount());
		}
	}

	/*
	 * ------------------------ Inventory data structures ------------------------
	 */

	// Primary index by item id
	private final Map<String, Item> itemsById = new HashMap<>();

	// Keeps insertion order (can be used to display newly added items first)
	private final LinkedList<String> insertionOrder = new LinkedList<>();

	// Stack of recently removed item IDs (undo-like / history example)
	private final Stack<String> removedStack = new Stack<>();

	// Sales history
	private final List<SalesRecord> salesHistory = new ArrayList<>();

	// Running counters for invoice/id generation
	private int nextItemNumber = 1;
	private int nextInvoiceNumber = 1;

	/*
	 * ------------------------ Main operations ------------------------
	 */

	// Generate a new unique ID (simple, incremental)
	private String generateItemId() {
		return String.format("DM%04d", nextItemNumber++);
	}

	private String generateInvoiceId() {
		return String.format("INV%06d", nextInvoiceNumber++);
	}

	// Add new item (if idParam is null, generate one)
	public Item addItem(String idParam, String name, String category, int qty, double price, String supplier) {
		String id = idParam != null ? idParam : generateItemId();
		if (itemsById.containsKey(id)) {
			// If ID exists, append suffix to make unique (rare)
			id = id + "_" + System.currentTimeMillis();
		}
		Item it = new Item(id, name, category, Math.max(0, qty), Math.max(0.0, price), supplier);
		itemsById.put(it.getId(), it);
		insertionOrder.addFirst(it.getId()); // newest first
		return it;
	}

	// Update item fields
	public boolean updateItem(String id, String newName, String newCategory, Integer newQty, Double newPrice,
			String newSupplier) {
		Item it = itemsById.get(id);
		if (it == null)
			return false;
		if (newName != null && !newName.trim().isEmpty())
			it.setName(newName.trim());
		if (newCategory != null && !newCategory.trim().isEmpty())
			it.setCategory(newCategory.trim());
		if (newQty != null)
			it.setQuantity(Math.max(0, newQty));
		if (newPrice != null)
			it.setPrice(Math.max(0.0, newPrice));
		if (newSupplier != null)
			it.setSupplier(newSupplier.trim());
		return true;
	}

	// Remove an item completely (returns removed item or null)
	public Item removeItem(String id) {
		Item removed = itemsById.remove(id);
		if (removed != null) {
			insertionOrder.remove(id);
			removedStack.push(id);
		}
		return removed;
	}

	// Restock (increase quantity)
	public boolean restock(String id, int amount) {
		Item it = itemsById.get(id);
		if (it == null)
			return false;
		if (amount <= 0)
			return false;
		it.setQuantity(it.getQuantity() + amount);
		return true;
	}

	// Sell items (creates SalesRecord, decrements stock). sells: map itemId ->
	// quantity
	public SalesRecord sellItems(Map<String, Integer> sells) throws IllegalArgumentException {
		List<SoldLine> lines = new ArrayList<>();
		// Validate availability first
		for (Map.Entry<String, Integer> e : sells.entrySet()) {
			String id = e.getKey();
			int qty = e.getValue();
			Item it = itemsById.get(id);
			if (it == null)
				throw new IllegalArgumentException("Item ID not found: " + id);
			if (qty <= 0)
				throw new IllegalArgumentException("Invalid qty for " + id);
			if (it.getQuantity() < qty)
				throw new IllegalArgumentException("Insufficient stock for " + id);
			lines.add(new SoldLine(id, it.getName(), qty, it.getPrice()));
		}

		// All OK — decrease stock
		for (SoldLine sl : lines) {
			Item it = itemsById.get(sl.getItemId());
			it.setQuantity(it.getQuantity() - sl.getQty());
		}

		String invoice = generateInvoiceId();
		SalesRecord record = new SalesRecord(invoice, lines);
		salesHistory.add(record);
		return record;
	}

	/*
	 * ------------------------ Query / reporting helpers ------------------------
	 */

	// Search by ID
	public Item searchById(String id) {
		return itemsById.get(id);
	}

	// Search by name (case-insensitive substring)
	public List<Item> searchByName(String nameFragment) {
		List<Item> res = new ArrayList<>();
		String frag = nameFragment == null ? "" : nameFragment.trim().toLowerCase();
		for (Item it : itemsById.values()) {
			if (it.getName().toLowerCase().contains(frag))
				res.add(it);
		}
		return res;
	}

	// Search by category
	public List<Item> searchByCategory(String category) {
		List<Item> res = new ArrayList<>();
		String cat = category == null ? "" : category.trim().toLowerCase();
		for (Item it : itemsById.values()) {
			if (it.getCategory().toLowerCase().equals(cat))
				res.add(it);
		}
		return res;
	}

	// List all items (unsorted)
	public List<Item> listAllItems() {
		List<Item> out = new ArrayList<>();
		for (String id : insertionOrder) {
			Item it = itemsById.get(id);
			if (it != null)
				out.add(it);
		}
		return out;
	}

	// Return items sorted by name
	public List<Item> listSortedByName() {
		List<Item> list = new ArrayList<>(itemsById.values());
		list.sort(Comparator.comparing(Item::getName, String.CASE_INSENSITIVE_ORDER));
		return list;
	}

	// Return items sorted by price ascending
	public List<Item> listSortedByPrice() {
		List<Item> list = new ArrayList<>(itemsById.values());
		list.sort(Comparator.comparingDouble(Item::getPrice));
		return list;
	}

	// Return items sorted by quantity ascending
	public List<Item> listSortedByQuantity() {
		List<Item> list = new ArrayList<>(itemsById.values());
		list.sort(Comparator.comparingInt(Item::getQuantity));
		return list;
	}

	// Low stock report (threshold)
	public List<Item> lowStockReport(int threshold) {
		List<Item> res = new ArrayList<>();
		for (Item it : itemsById.values())
			if (it.getQuantity() <= threshold)
				res.add(it);
		res.sort(Comparator.comparingInt(Item::getQuantity));
		return res;
	}

	// Sales summary (total revenue)
	public double getTotalRevenue() {
		double t = 0.0;
		for (SalesRecord r : salesHistory)
			t += r.getTotalAmount();
		return t;
	}

	// Get sales records
	public List<SalesRecord> getSalesHistory() {
		return Collections.unmodifiableList(salesHistory);
	}

	/*
	 * ------------------------ Persistence (save / load) ------------------------
	 */

	public boolean saveToFile(String path) {
		try (ObjectOutputStream oos = new ObjectOutputStream(new FileOutputStream(path))) {
			oos.writeObject(this);
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	public static InventorySystem loadFromFile(String path) throws IOException, ClassNotFoundException {
		try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(path))) {
			Object obj = ois.readObject();
			if (obj instanceof InventorySystem) {
				return (InventorySystem) obj;
			} else {
				throw new ClassNotFoundException("File does not contain InventorySystem");
			}
		}
	}

	/*
	 * ------------------------ Console UI (static helper main)
	 * ------------------------
	 */
	private static final Scanner SC = new Scanner(System.in);

	private static String readLine(String prompt) {
		System.out.print(prompt);
		return SC.nextLine().trim();
	}

	private static int readInt(String prompt, int fallback) {
		while (true) {
			String s = readLine(prompt);
			if (s.isEmpty())
				return fallback;
			try {
				return Integer.parseInt(s);
			} catch (NumberFormatException e) {
				System.out.println("Invalid integer. Try again.");
			}
		}
	}

	private static double readDouble(String prompt, double fallback) {
		while (true) {
			String s = readLine(prompt);
			if (s.isEmpty())
				return fallback;
			try {
				return Double.parseDouble(s);
			} catch (NumberFormatException e) {
				System.out.println("Invalid number. Try again.");
			}
		}
	}

	// Print an item list nicely
	private static void printItems(List<Item> items) {
		if (items.isEmpty()) {
			System.out.println("No items found.");
			return;
		}
		for (Item it : items)
			System.out.println(it);
	}

	// Print a sales invoice to console (human readable)
	private static void printInvoice(SalesRecord rec) {
		System.out.println("--------------------------------------------------");
		System.out.println("                    DMART INVOICE                 ");
		System.out.println("Invoice ID: " + rec.getInvoiceId());
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
		System.out.println("Time: " + sdf.format(new Date(rec.getTimestamp())));
		System.out.println("--------------------------------------------------");
		for (SoldLine l : rec.getLines()) {
			System.out.printf("%-30s %3dx  ₹%.2f -> ₹%.2f%n", l.getItemName(), l.getQty(), l.getUnitPrice(),
					l.getAmount());
		}
		System.out.println("--------------------------------------------------");
		System.out.printf("TOTAL: ₹%.2f%n", rec.getTotalAmount());
		System.out.println("--------------------------------------------------");
	}

	// Interactive menu
	public static void main(String[] args) {
		InventorySystem system = new InventorySystem();

		// Optional: load from default file if exists
		String defaultDataFile = "dmart_inventory.dat";
		try {
			File f = new File(defaultDataFile);
			if (f.exists()) {
				InventorySystem loaded = loadFromFile(defaultDataFile);
				if (loaded != null) {
					system = loaded;
					System.out.println("Loaded inventory from " + defaultDataFile);
				}
			}
		} catch (Exception e) {
			System.out.println("Could not load previous data (continuing with blank inventory).");
		}

		boolean exit = false;
		while (!exit) {
			System.out.println("\n=== DMART INVENTORY MANAGEMENT ===");
			System.out.println("1. Add New Item");
			System.out.println("2. Update Item");
			System.out.println("3. Remove Item");
			System.out.println("4. Restock Item");
			System.out.println("5. Sell (Create Invoice)");
			System.out.println("6. Search Item (ID / Name / Category)");
			System.out.println("7. List Items (All / Sorted)");
			System.out.println("8. Low Stock Report");
			System.out.println("9. View Sales History & Revenue");
			System.out.println("10. Save Data");
			System.out.println("11. Load Data");
			System.out.println("12. Exit");
			int choice = readInt("Choose option: ", -1);

			switch (choice) {
			case 1: {
				System.out.println("--- Add New Item ---");
				String name = readLine("Name: ");
				String cat = readLine("Category: ");
				int qty = readInt("Quantity (integer): ", 0);
				double price = readDouble("Price per unit (e.g. 59.99): ", 0.0);
				String supplier = readLine("Supplier: ");
				Item added = system.addItem(null, name, cat, qty, price, supplier);
				System.out.println("Added: " + added);
				break;
			}
			case 2: {
				System.out.println("--- Update Item ---");
				String id = readLine("Enter Item ID: ");
				Item it = system.searchById(id);
				if (it == null) {
					System.out.println("Item not found: " + id);
					break;
				}
				System.out.println("Current: " + it);
				String newName = readLine("New name (enter to skip): ");
				String newCat = readLine("New category (enter to skip): ");
				Integer newQty = null;
				String q = readLine("New quantity (enter to skip): ");
				if (!q.isEmpty()) {
					try {
						newQty = Integer.parseInt(q);
					} catch (NumberFormatException ex) {
						System.out.println("Invalid qty ignored.");
					}
				}
				Double newPrice = null;
				String p = readLine("New price (enter to skip): ");
				if (!p.isEmpty()) {
					try {
						newPrice = Double.parseDouble(p);
					} catch (NumberFormatException ex) {
						System.out.println("Invalid price ignored.");
					}
				}
				String newSup = readLine("New supplier (enter to skip): ");
				boolean ok = system.updateItem(id, newName.isEmpty() ? null : newName, newCat.isEmpty() ? null : newCat,
						newQty, newPrice, newSup.isEmpty() ? null : newSup);
				System.out.println(ok ? "Updated successfully." : "Update failed.");
				break;
			}
			case 3: {
				System.out.println("--- Remove Item ---");
				String id = readLine("Enter Item ID to remove: ");
				Item removed = system.removeItem(id);
				System.out.println(removed == null ? "Item ID not found." : "Removed: " + removed);
				break;
			}
			case 4: {
				System.out.println("--- Restock Item ---");
				String id = readLine("Item ID: ");
				int amt = readInt("Amount to add: ", 0);
				boolean ok = system.restock(id, amt);
				System.out.println(ok ? "Restocked." : "Restock failed (invalid id/amount).");
				break;
			}
			case 5: {
				System.out.println("--- Sell (Create Invoice) ---");
				Map<String, Integer> sells = new LinkedHashMap<>();
				while (true) {
					String id = readLine("Item ID (blank to finish): ");
					if (id.isEmpty())
						break;
					Item it = system.searchById(id);
					if (it == null) {
						System.out.println("Not found.");
						continue;
					}
					System.out.println("Found: " + it);
					int qty = readInt("Quantity to sell: ", 0);
					if (qty <= 0) {
						System.out.println("Qty must be > 0.");
						continue;
					}
					if (qty > it.getQuantity()) {
						System.out.println("Insufficient stock. Available: " + it.getQuantity());
						continue;
					}
					sells.put(id, sells.getOrDefault(id, 0) + qty);
				}
				if (sells.isEmpty()) {
					System.out.println("No items added to invoice.");
					break;
				}
				try {
					SalesRecord rec = system.sellItems(sells);
					System.out.println("Sale successful. Invoice generated:");
					printInvoice(rec);
				} catch (IllegalArgumentException ex) {
					System.out.println("Sale failed: " + ex.getMessage());
				}
				break;
			}
			case 6: {
				System.out.println("--- Search Item ---");
				System.out.println("a) By ID  b) By Name  c) By Category");
				String opt = readLine("Choose (a/b/c): ").toLowerCase();
				switch (opt) {
				case "a": {
					String id = readLine("Enter ID: ");
					Item it = system.searchById(id);
					System.out.println(it == null ? "Not found." : it);
					break;
				}
				case "b": {
					String frag = readLine("Name fragment: ");
					List<Item> res = system.searchByName(frag);
					printItems(res);
					break;
				}
				case "c": {
					String cat = readLine("Category: ");
					List<Item> res = system.searchByCategory(cat);
					printItems(res);
					break;
				}
				default:
					System.out.println("Invalid option.");
				}
				break;
			}
			case 7: {
				System.out.println("--- List Items ---");
				System.out.println("a) All (newest first)  b) Sort by name  c) Sort by price  d) Sort by qty");
				String opt = readLine("Choose (a/b/c/d): ").toLowerCase();
				List<Item> out;
				switch (opt) {
				case "a":
					out = system.listAllItems();
					break;
				case "b":
					out = system.listSortedByName();
					break;
				case "c":
					out = system.listSortedByPrice();
					break;
				case "d":
					out = system.listSortedByQuantity();
					break;
				default: {
					System.out.println("Invalid.");
					out = Collections.emptyList();
				}
				}
				printItems(out);
				break;
			}
			case 8: {
				System.out.println("--- Low Stock Report ---");
				int th = readInt("Threshold (e.g. 5): ", 5);
				List<Item> low = system.lowStockReport(th);
				printItems(low);
				break;
			}
			case 9: {
				System.out.println("--- Sales History & Revenue ---");
				List<SalesRecord> hist = system.getSalesHistory();
				if (hist.isEmpty()) {
					System.out.println("No sales yet.");
				} else {
					for (SalesRecord r : hist)
						System.out.println(r);
					System.out.printf("Total Revenue: ₹%.2f%n", system.getTotalRevenue());
					System.out.println("To print full invoice details, enter invoice id (blank to skip): ");
					String inv = readLine("Invoice ID: ");
					if (!inv.isEmpty()) {
						boolean found = false;
						for (SalesRecord r : hist) {
							if (r.getInvoiceId().equalsIgnoreCase(inv)) {
								printInvoice(r);
								found = true;
								break;
							}
						}
						if (!found)
							System.out.println("Invoice not found.");
					}
				}
				break;
			}
			case 10: {
				String path = readLine("Enter filename to save (default: " + defaultDataFile + "): ");
				if (path.isEmpty())
					path = defaultDataFile;
				boolean ok = system.saveToFile(path);
				System.out.println(ok ? "Saved to " + path : "Save failed.");
				break;
			}
			case 11: {
				String path = readLine("Enter filename to load (default: " + defaultDataFile + "): ");
				if (path.isEmpty())
					path = defaultDataFile;
				try {
					InventorySystem loaded = loadFromFile(path);
					if (loaded != null) {
						system = loaded;
						System.out.println("Loaded data from " + path);
					}
				} catch (Exception e) {
					System.out.println("Load failed: " + e.getMessage());
				}
				break;
			}
			case 12: {
				// Before exit, recommend saving
				String save = readLine("Save data before exit? (y/n): ").toLowerCase();
				if (save.equals("y") || save.equals("yes")) {
					boolean ok = system.saveToFile(defaultDataFile);
					System.out.println(ok ? "Saved." : "Save failed.");
				}
				exit = true;
				break;
			}
			default:
				System.out.println("Invalid option.");
			}
		}

		System.out.println("Goodbye — Inventory System closed.");
	}
}
