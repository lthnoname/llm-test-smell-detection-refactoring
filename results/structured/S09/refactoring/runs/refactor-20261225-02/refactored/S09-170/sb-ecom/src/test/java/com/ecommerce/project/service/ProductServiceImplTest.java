package com.ecommerce.project.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import com.ecommerce.project.dto.ProductRequestDTO;
import com.ecommerce.project.dto.ProductResponseDTO;
import com.ecommerce.project.exception.ResourceNotFoundException;
import com.ecommerce.project.model.Category;
import com.ecommerce.project.model.Product;
import com.ecommerce.project.repository.CategoryRepository;
import com.ecommerce.project.repository.ProductRepository;

@ExtendWith(MockitoExtension.class)
public class ProductServiceImplTest {
	private static final long PRODUCT_ONE_ID = 1001L;
	private static final long PRODUCT_TWO_ID = 1002L;
	private static final long SAVED_PRODUCT_ID = 1003L;
	private static final long MISSING_DELETE_PRODUCT_ID = 999L;
	private static final long MISSING_ENTITY_ID = 99L;
	private static final int PRODUCT_ONE_STOCK = 50;
	private static final int PRODUCT_TWO_STOCK = 100;
	private static final int REQUESTED_STOCK = 30;
	private static final int UPDATED_STOCK = 40;
	private static final int OTHER_EXPECTED_PRODUCT_COUNT = 2;
	private static final int TEST_PAGE_SIZE = 10;

	@Mock
	private ProductRepository proRepo;
	
	@Mock
	private CategoryRepository catRepo;
	
	@InjectMocks
	private ProductServiceImpl proServ;
	
	private Product pro1;
	private Product pro2;
	private Category category;
	private ProductRequestDTO proReqDTO;
	
	@BeforeEach
	public void setUp() {
		// Create test category
		category = new Category();
		category.setCategoryId(1L);
		category.setCategoryName("Electronics");
		category.setDescription("Electronic Devices");
		
		// Create test products
		pro1 = new Product();
		pro1.setProductId(PRODUCT_ONE_ID);
		pro1.setProductName("MacBook Pro");
		pro1.setDescription("16-inch laptop");
		pro1.setPrice(new BigDecimal("2499.99"));
		pro1.setStockQuantity(PRODUCT_ONE_STOCK);
		pro1.setActive(true);
		pro1.setCategory(category);
		
		pro2 = new Product();
		pro2.setProductId(PRODUCT_TWO_ID);
		pro2.setProductName("iPhone 15");
		pro2.setDescription("Latest iPhone");
		pro2.setPrice(new BigDecimal("899.99"));
		pro2.setStockQuantity(PRODUCT_TWO_STOCK);
		pro2.setActive(true);
		pro2.setCategory(category);
		
		// Create Request DTO
		proReqDTO = new ProductRequestDTO();
		proReqDTO.setProductName("iPad Pro");
		proReqDTO.setDescription("12.9-inch tablet");
		proReqDTO.setPrice(new BigDecimal("1099.99"));
		proReqDTO.setStockQuantity(REQUESTED_STOCK);
		proReqDTO.setImageUrl("https://example.com/ipad.jpg");
		proReqDTO.setCategoryId(1L);
	}
	
	@Test
	public void getAllProducts_ShouldReturnList() {
		when(proRepo.findAll()).thenReturn(Arrays.asList(pro1, pro2));
		
		List<ProductResponseDTO> result = proServ.getAllProducts();
		
		assertNotNull(result);
		assertEquals(OTHER_EXPECTED_PRODUCT_COUNT, result.size());
		assertEquals("MacBook Pro", result.get(0).getProductName());
		assertEquals("iPhone 15", result.get(1).getProductName());
		
		verify(proRepo, times(1)).findAll();
	}
	
	@Test
	public void getProductById_ShouldReturnProduct() {
		when(proRepo.findById(PRODUCT_ONE_ID)).thenReturn(Optional.of(pro1));
		
		ProductResponseDTO res = proServ.getProductById(PRODUCT_ONE_ID);
		
		assertNotNull(res);
		assertEquals(PRODUCT_ONE_ID, res.getProductId());
		assertEquals("MacBook Pro", res.getProductName());
		assertEquals(new BigDecimal("2499.99"), res.getPrice());
		
		verify(proRepo, times(1)).findById(PRODUCT_ONE_ID);
	}
	
	@Test
	public void getProductById_ShouldFail_WhenNotFound() {
		when(proRepo.findById(MISSING_ENTITY_ID)).thenReturn(Optional.empty());
		
		assertThrows(
				ResourceNotFoundException.class,
				() -> proServ.getProductById(MISSING_ENTITY_ID)
		);
		
		verify(proRepo, times(1)).findById(MISSING_ENTITY_ID);
	}
	
	@Test
	public void createProduct_ShouldSucess() {
		Product savedProduct = new Product();
		savedProduct.setProductId(SAVED_PRODUCT_ID);
		savedProduct.setProductName("iPad Pro");
		savedProduct.setPrice(new BigDecimal("1099.99"));
		savedProduct.setCategory(category);
		
		when(catRepo.findById(1L)).thenReturn(Optional.of(category));
		when(proRepo.save(any(Product.class))).thenReturn(savedProduct);
		
		ProductResponseDTO res = proServ.createProduct(proReqDTO);
		
		assertNotNull(res);
		assertEquals("iPad Pro", res.getProductName());
        assertEquals(1L, res.getCategoryId());
        
		verify(catRepo, times(1)).findById(1L);
		verify(proRepo, times(1)).save(any(Product.class));
	}
	
	@Test
	public void createProduct_ShouldFail_WhenCategoryNotFound() {
		when(catRepo.findById(MISSING_ENTITY_ID)).thenReturn(Optional.empty());
		proReqDTO.setCategoryId(MISSING_ENTITY_ID);
		
		assertThrows(
				ResourceNotFoundException.class,
				() -> proServ.createProduct(proReqDTO)
		);
		
		verify(catRepo, times(1)).findById(MISSING_ENTITY_ID);
		verify(proRepo, never()).save(any(Product.class));
	}
	
	@Test
	public void deleteProduct_ShouldSuccess() {
		when(proRepo.findById(PRODUCT_ONE_ID)).thenReturn(Optional.of(pro1));
		doNothing().when(proRepo).delete(pro1);
		
		String result = proServ.deleteProduct(PRODUCT_ONE_ID);
		assertTrue(result.contains("deleted successfully"));
		verify(proRepo, times(1)).findById(PRODUCT_ONE_ID);
		verify(proRepo, times(1)).delete(pro1);
	}
	
	@Test
	public void deleteProduct_ShouldFail_WhenNotFound() {
	    // Arrange
	    when(proRepo.findById(MISSING_DELETE_PRODUCT_ID)).thenReturn(Optional.empty());
	    
	    // Act & Assert
	    assertThrows(ResourceNotFoundException.class,
	        () -> proServ.deleteProduct(MISSING_DELETE_PRODUCT_ID));
	    
	    verify(proRepo, times(1)).findById(MISSING_DELETE_PRODUCT_ID);
	    verify(proRepo, never()).delete(any(Product.class));
	}
	
	@Test
	public void updateProduct_ShouldSuccess() {
		ProductRequestDTO updateDTO = new ProductRequestDTO();
		updateDTO.setProductName("Updated MacBook Pro");
	    updateDTO.setDescription("Updated 16-inch laptop");
	    updateDTO.setPrice(new BigDecimal("2699.99"));
	    updateDTO.setStockQuantity(UPDATED_STOCK);
	    updateDTO.setImageUrl("https://example.com/updated.jpg");
	    updateDTO.setCategoryId(1L);
	    
	    Product updatedProduct = new Product();
	    updatedProduct.setProductId(PRODUCT_ONE_ID);
	    updatedProduct.setProductName("Updated MacBook Pro");
	    updatedProduct.setPrice(new BigDecimal("2699.99"));
	    updatedProduct.setCategory(category);
	    
	    when(proRepo.findById(PRODUCT_ONE_ID)).thenReturn(Optional.of(pro1));
	    when(catRepo.findById(1L)).thenReturn(Optional.of(category));
	    when(proRepo.save(any(Product.class))).thenReturn(updatedProduct);
	    
	    ProductResponseDTO res = proServ.updateProduct(PRODUCT_ONE_ID, updateDTO);
	    
	    assertNotNull(res);
	    assertEquals("Updated MacBook Pro", res.getProductName());
	    assertEquals(new BigDecimal("2699.99"), res.getPrice());
	    
	    verify(proRepo, times(1)).findById(PRODUCT_ONE_ID);
	    verify(catRepo, times(1)).findById(1L);
	    verify(proRepo, times(1)).save(any(Product.class));
	}
	
	@Test
	public void updateProduct_ShouldFail_WhenProductNotFound() {
		when(proRepo.findById(MISSING_ENTITY_ID)).thenReturn(Optional.empty());
		
		assertThrows(ResourceNotFoundException.class,
				() -> proServ.updateProduct(MISSING_ENTITY_ID, proReqDTO));
		
		verify(proRepo, times(1)).findById(MISSING_ENTITY_ID);
		verify(proRepo, never()).save(any(Product.class));
	}
	
	@Test
	public void searchProducts_ShouldReturnMatchingProducts() {
		when(proRepo.findByProductNameContainingIgnoreCase("mac"))
			.thenReturn(Arrays.asList(pro1));
		
		List<ProductResponseDTO> result = proServ.searchProducts("mac");
		
		assertNotNull(result);
		assertEquals(1, result.size());
		assertEquals("MacBook Pro", result.get(0).getProductName());
		
		verify(proRepo, times(1)).findByProductNameContainingIgnoreCase("mac");
	}
	
	@Test
	public void getProductsByCategory_ShouldReturnProducts() {
		when(catRepo.findById(1L)).thenReturn(Optional.of(category));
		when(proRepo.findByCategoryCategoryId(1L)).thenReturn(Arrays.asList(pro1, pro2));
		
		List<ProductResponseDTO> res = proServ.getProductsByCategory(1L);
		
		assertNotNull(res);
		assertEquals(OTHER_EXPECTED_PRODUCT_COUNT, res.size());
		
		verify(catRepo, times(1)).findById(1L);
		verify(proRepo, times(1)).findByCategoryCategoryId(1L);
	}
	
	@Test
	public void getAllProductsWithPagination_ShouldReturnPage() {
		Pageable pageable = PageRequest.of(0, TEST_PAGE_SIZE);
		List<Product> prodList = Arrays.asList(pro1, pro2);
		Page<Product> productPage = new PageImpl<>(prodList, pageable, OTHER_EXPECTED_PRODUCT_COUNT);
		
		when(proRepo.findAll(pageable)).thenReturn(productPage);
		
		Page<ProductResponseDTO> result = proServ.getAllProducts(pageable);
		
		assertNotNull(result);
		assertEquals(OTHER_EXPECTED_PRODUCT_COUNT, result.getTotalElements());
		assertEquals(OTHER_EXPECTED_PRODUCT_COUNT, result.getContent().size());
		assertEquals("MacBook Pro", result.getContent().get(0).getProductName());
		
		verify(proRepo, times(1)).findAll(pageable);
	}
	
	@Test
	public void getProductsByCategoryWithPagination_ShouldReturnPage() {
		Pageable pageable = PageRequest.of(0, TEST_PAGE_SIZE);
		List<Product> prodList = Arrays.asList(pro1, pro2);
		Page<Product> prodPage = new PageImpl<>(prodList, pageable, OTHER_EXPECTED_PRODUCT_COUNT);
				
		when(catRepo.findById(1L)).thenReturn(Optional.of(category));
		when(proRepo.findByCategoryCategoryId(1L, pageable)).thenReturn(prodPage);
		
		Page<ProductResponseDTO> res = proServ.getProductsByCategory(1L, pageable);
		
		assertNotNull(res);
		assertEquals(OTHER_EXPECTED_PRODUCT_COUNT, res.getTotalElements());
		assertEquals(OTHER_EXPECTED_PRODUCT_COUNT, res.getContent().size());
		
		verify(catRepo, times(1)).findById(1L);
		verify(proRepo, times(1)).findByCategoryCategoryId(1L, pageable);
	}
}
