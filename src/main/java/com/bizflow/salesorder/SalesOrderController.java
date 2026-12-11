package com.bizflow.salesorder;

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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.bizflow.common.PageResponse;
import com.bizflow.common.PagedQueries;

import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/sales-orders")
@Transactional
public class SalesOrderController {

	private final SalesOrderRepository salesOrderRepository;
	private final SalePostingService salePostingService;

	public SalesOrderController(SalesOrderRepository salesOrderRepository, SalePostingService salePostingService) {
		this.salesOrderRepository = salesOrderRepository;
		this.salePostingService = salePostingService;
	}

	@GetMapping
	public PageResponse<SalesOrder> list(@RequestParam(required = false) LocalDate fromDate,
			@RequestParam(required = false) LocalDate toDate,
			@PageableDefault(size = 20, sort = { "salesDate", "id" }) Pageable pageable) {
		Specification<SalesOrder> spec = (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (fromDate != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("salesDate"), fromDate));
			}
			if (toDate != null) {
				predicates.add(cb.lessThanOrEqualTo(root.get("salesDate"), toDate));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		Page<SalesOrder> page = salesOrderRepository.findAll(spec, pageable);
		return PagedQueries.loadByIds(page, SalesOrder::getId, salesOrderRepository::findByIdIn);
	}

	@GetMapping("/{id}")
	public SalesOrder get(@PathVariable Long id) {
		return salesOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Sales order not found"));
	}

	@PostMapping
	public ResponseEntity<SalesOrder> create(@Valid @RequestBody SalesOrderRequest request) {
		SalesOrder order = new SalesOrder();
		applyRequest(order, request);
		SalesOrder saved = salesOrderRepository.save(order);
		SalesOrder loaded = salesOrderRepository.findById(saved.getId()).orElse(saved);
		salePostingService.applySale(loaded);
		return ResponseEntity.created(URI.create("/sales-orders/" + loaded.getId())).body(loaded);
	}

	@PutMapping("/{id}")
	public SalesOrder update(@PathVariable Long id, @Valid @RequestBody SalesOrderRequest request) {
		SalesOrder order = salesOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Sales order not found"));
		Long previousCustomerId = order.getCustomerId();
		var previousItems = SalePostingService.snapshot(order.getItems());
		applyRequest(order, request);
		salesOrderRepository.save(order);
		salePostingService.reverseSale(id, previousCustomerId, previousItems);
		SalesOrder loaded = salesOrderRepository.findById(id).orElse(order);
		salePostingService.applySale(loaded);
		return loaded;
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		SalesOrder order = salesOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Sales order not found"));
		var previousItems = SalePostingService.snapshot(order.getItems());
		Long customerId = order.getCustomerId();
		salesOrderRepository.delete(order);
		salePostingService.reverseSale(id, customerId, previousItems);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/items")
	public ResponseEntity<SalesOrderItem> addItem(@PathVariable Long id,
			@Valid @RequestBody SalesOrderItemRequest request) {
		SalesOrder order = salesOrderRepository.findById(id)
				.orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Sales order not found"));
		SalesOrderItem item = toItem(request);
		order.addItem(item);
		order.setSalesTotalAmount(order.getSalesTotalAmount().add(item.getTotalAmount()));
		salesOrderRepository.save(order);
		SalesOrder loaded = salesOrderRepository.findById(id).orElse(order);
		salePostingService.syncSaleLedger(loaded);
		salePostingService.removeStock(item);
		return ResponseEntity.status(201).body(item);
	}

	private static void applyRequest(SalesOrder order, SalesOrderRequest request) {
		order.setSalesDate(request.getSalesDate());
		order.setInvoiceNumber(request.getInvoiceNumber());
		order.setCustomerId(request.getCustomerId());
		order.setCustomerName(request.getCustomerName());
		order.setCashDiscount(zeroIfNull(request.getCashDiscount()));
		order.setCgst(zeroIfNull(request.getCgst()));
		order.setSgst(zeroIfNull(request.getSgst()));
		order.clearItems();

		BigDecimal itemsTotal = BigDecimal.ZERO;
		if (request.getItems() != null) {
			for (SalesOrderItemRequest itemRequest : request.getItems()) {
				SalesOrderItem item = toItem(itemRequest);
				order.addItem(item);
				itemsTotal = itemsTotal.add(item.getTotalAmount());
			}
		}

		if (request.getSalesTotalAmount() != null) {
			order.setSalesTotalAmount(request.getSalesTotalAmount());
		}
		else {
			order.setSalesTotalAmount(itemsTotal);
		}
	}

	private static SalesOrderItem toItem(SalesOrderItemRequest request) {
		SalesOrderItem item = new SalesOrderItem();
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
