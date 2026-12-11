package com.bizflow.purchaseorder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.bizflow.common.PageResponse;
import com.bizflow.common.PagedQueries;

import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/purchase-orders")
@Transactional
public class PurchaseOrderController {

	private final PurchaseOrderRepository purchaseOrderRepository;
	private final PurchasePostingService purchasePostingService;

	public PurchaseOrderController(PurchaseOrderRepository purchaseOrderRepository,
			PurchasePostingService purchasePostingService) {
		this.purchaseOrderRepository = purchaseOrderRepository;
		this.purchasePostingService = purchasePostingService;
	}

	@GetMapping
	public PageResponse<PurchaseOrder> list(@RequestParam(required = false) LocalDate fromDate,
			@RequestParam(required = false) LocalDate toDate,
			@PageableDefault(size = 20, sort = { "purchaseDate", "id" }) Pageable pageable) {
		Specification<PurchaseOrder> spec = (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (fromDate != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("purchaseDate"), fromDate));
			}
			if (toDate != null) {
				predicates.add(cb.lessThanOrEqualTo(root.get("purchaseDate"), toDate));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		Page<PurchaseOrder> page = purchaseOrderRepository.findAll(spec, pageable);
		return PagedQueries.loadByIds(page, PurchaseOrder::getId, purchaseOrderRepository::findByIdIn);
	}

	@GetMapping("/{id}")
	public PurchaseOrder get(@PathVariable Long id) {
		return purchaseOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Purchase order not found"));
	}

	@PostMapping
	public ResponseEntity<PurchaseOrder> create(@Valid @RequestBody PurchaseOrderRequest request) {
		PurchaseOrder order = new PurchaseOrder();
		applyRequest(order, request);
		PurchaseOrder saved = purchaseOrderRepository.save(order);
		PurchaseOrder loaded = purchaseOrderRepository.findById(saved.getId()).orElse(saved);
		purchasePostingService.applyPurchase(loaded);
		return ResponseEntity.created(URI.create("/purchase-orders/" + loaded.getId())).body(loaded);
	}

	@PutMapping("/{id}")
	public PurchaseOrder update(@PathVariable Long id, @Valid @RequestBody PurchaseOrderRequest request) {
		PurchaseOrder order = purchaseOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Purchase order not found"));
		Long previousVendorId = order.getVendorId();
		var previousItems = PurchasePostingService.snapshot(order.getItems());
		applyRequest(order, request);
		purchaseOrderRepository.save(order);
		purchasePostingService.reversePurchase(id, previousVendorId, previousItems);
		PurchaseOrder loaded = purchaseOrderRepository.findById(id).orElse(order);
		purchasePostingService.applyPurchase(loaded);
		return loaded;
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		PurchaseOrder order = purchaseOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Purchase order not found"));
		var previousItems = PurchasePostingService.snapshot(order.getItems());
		Long vendorId = order.getVendorId();
		purchaseOrderRepository.delete(order);
		purchasePostingService.reversePurchase(id, vendorId, previousItems);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/items")
	public ResponseEntity<PurchaseOrderItem> addItem(@PathVariable Long id,
			@Valid @RequestBody PurchaseOrderItemRequest request) {
		PurchaseOrder order = purchaseOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Purchase order not found"));
		PurchaseOrderItem item = toItem(request);
		order.addItem(item);
		order.setPurchaseTotalAmount(order.getPurchaseTotalAmount().add(item.getTotalAmount()));
		purchaseOrderRepository.save(order);
		PurchaseOrder loaded = purchaseOrderRepository.findById(id).orElse(order);
		purchasePostingService.syncPurchaseLedger(loaded);
		purchasePostingService.addStock(item);
		return ResponseEntity.status(201).body(item);
	}

	private static void applyRequest(PurchaseOrder order, PurchaseOrderRequest request) {
		order.setPurchaseDate(request.getPurchaseDate());
		order.setInvoiceNumber(request.getInvoiceNumber());
		order.setVendorId(request.getVendorId());
		order.setVendorName(request.getVendorName());
		order.setCashDiscount(zeroIfNull(request.getCashDiscount()));
		order.setCgst(zeroIfNull(request.getCgst()));
		order.setSgst(zeroIfNull(request.getSgst()));
		order.clearItems();

		BigDecimal itemsTotal = BigDecimal.ZERO;
		if (request.getItems() != null) {
			for (PurchaseOrderItemRequest itemRequest : request.getItems()) {
				PurchaseOrderItem item = toItem(itemRequest);
				order.addItem(item);
				itemsTotal = itemsTotal.add(item.getTotalAmount());
			}
		}

		if (request.getPurchaseTotalAmount() != null) {
			order.setPurchaseTotalAmount(request.getPurchaseTotalAmount());
		}
		else {
			order.setPurchaseTotalAmount(itemsTotal);
		}
	}

	private static PurchaseOrderItem toItem(PurchaseOrderItemRequest request) {
		PurchaseOrderItem item = new PurchaseOrderItem();
		item.setProductId(request.getProductId());
		item.setQty(request.getQty());
		item.setUnit(request.getUnit());
		BigDecimal inclusiveRate = request.getRate() != null ? request.getRate() : BigDecimal.ZERO;
		BigDecimal gstPercent = zeroIfNull(request.getGstPercent());
		item.setRate(inclusiveRate);
		item.setRateExcludingGst(rateExcludingGst(inclusiveRate, gstPercent));
		item.setDiscount(zeroIfNull(request.getDiscount()));
		item.setGstPercent(gstPercent);
		if (request.getTotalAmount() != null) {
			item.setTotalAmount(request.getTotalAmount());
		}
		else {
			BigDecimal qty = request.getQty() != null ? request.getQty() : BigDecimal.ZERO;
			item.setTotalAmount(qty.multiply(inclusiveRate).subtract(item.getDiscount()).setScale(2, RoundingMode.HALF_UP));
		}
		return item;
	}

	private static BigDecimal rateExcludingGst(BigDecimal inclusiveRate, BigDecimal gstPercent) {
		BigDecimal divisor = BigDecimal.ONE.add(gstPercent.divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP));
		return inclusiveRate.divide(divisor, 2, RoundingMode.HALF_UP);
	}

	private static BigDecimal zeroIfNull(BigDecimal value) {
		return value != null ? value : BigDecimal.ZERO;
	}

}
