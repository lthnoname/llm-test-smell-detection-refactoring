/*
 * Copyright 2012-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.samples.petclinic.owner;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledInNativeImage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.test.context.aot.DisabledInAotMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Test class for the {@link PetController}
 *
 * @author Colin But
 * @author Wick Dynex
 */
@WebMvcTest(value = PetController.class,
		includeFilters = @ComponentScan.Filter(value = PetTypeFormatter.class, type = FilterType.ASSIGNABLE_TYPE))
@DisabledInNativeImage
@DisabledInAotMode
class PetControllerTests {

	private static final int TEST_OWNER_ID = 1;

	private static final int TEST_PET_ID = 1;

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private OwnerRepository owners;

	@MockitoBean
	private PetTypeRepository types;

	private static ResultMatcher withMessage(String message, ResultMatcher matcher) {
		return result -> {
			try {
				matcher.match(result);
			}
			catch (AssertionError ex) {
				throw new AssertionError(message, ex);
			}
		};
	}

	@BeforeEach
	void setup() {
		PetType cat = new PetType();
		cat.setId(3);
		cat.setName("hamster");
		given(this.types.findPetTypes()).willReturn(List.of(cat));

		Owner owner = new Owner();
		Pet pet = new Pet();
		Pet dog = new Pet();
		owner.addPet(pet);
		owner.addPet(dog);
		pet.setId(TEST_PET_ID);
		dog.setId(TEST_PET_ID + 1);
		pet.setName("petty");
		dog.setName("doggy");
		given(this.owners.findById(TEST_OWNER_ID)).willReturn(Optional.of(owner));
	}

	@Test
	void initCreationForm() throws Exception {
		mockMvc.perform(get("/owners/{ownerId}/pets/new", TEST_OWNER_ID))
			.andExpect(withMessage("Response should be OK", status().isOk()))
			.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")))
			.andExpect(withMessage("Model should contain the pet", model().attributeExists("pet")));
	}

	@Test
	void processCreationFormSuccess() throws Exception {
		mockMvc
			.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
				.param("type", "hamster")
				.param("birthDate", "2015-02-12"))
			.andExpect(withMessage("Response should redirect", status().is3xxRedirection()))
			.andExpect(withMessage("Response should redirect to the owner", view().name("redirect:/owners/{ownerId}")));
	}

	@Nested
	class ProcessCreationFormHasErrors {

		@Test
		void processCreationFormWithBlankName() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "\t \n")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet name should have an error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Pet name should be required",
						model().attributeHasFieldErrorCode("pet", "name", "required")))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithDuplicateName() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "petty")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet name should have an error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Pet name should be rejected as a duplicate",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithMissingPetType() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet type should have an error", model().attributeHasFieldErrors("pet", "type")))
				.andExpect(withMessage("Pet type should be required",
						model().attributeHasFieldErrorCode("pet", "type", "required")))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithInvalidBirthDate() throws Exception {
			LocalDate currentDate = LocalDate.now();
			String futureBirthDate = currentDate.plusMonths(1).toString();

			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
					.param("birthDate", futureBirthDate))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet birth date should have an error",
						model().attributeHasFieldErrors("pet", "birthDate")))
				.andExpect(withMessage("Future birth date should be rejected",
						model().attributeHasFieldErrorCode("pet", "birthDate", "typeMismatch.birthDate")))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithDataIntegrityViolation() throws Exception {
			given(owners.saveAndFlush(any(Owner.class)))
				.willThrow(new DataIntegrityViolationException("Duplicate key: unique_owner_pet_name"));
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
					.param("type", "hamster")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet name should have an error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Pet name should be rejected as a duplicate",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void initUpdateForm() throws Exception {
			mockMvc.perform(get("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Model should contain the pet", model().attributeExists("pet")))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

	}

	@Test
	void processUpdateFormSuccess() throws Exception {
		mockMvc
			.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", "Betty")
				.param("type", "hamster")
				.param("birthDate", "2015-02-12"))
			.andExpect(withMessage("Response should redirect", status().is3xxRedirection()))
			.andExpect(withMessage("Response should redirect to the owner", view().name("redirect:/owners/{ownerId}")));
	}

	@Test
	void processUpdateFormWithSameName() throws Exception {
		mockMvc.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", "petty") // same
																														// name
																														// as
																														// existing
																														// pet
			.param("type", "hamster")
			.param("birthDate", "2015-02-12"))
			.andExpect(withMessage("Response should redirect", status().is3xxRedirection()))
			.andExpect(withMessage("Response should redirect to the owner", view().name("redirect:/owners/{ownerId}")));
	}

	@Nested
	class ProcessUpdateFormHasErrors {

		@Test
		void processUpdateFormWithDuplicateName() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID + 1)
					.param("name", "petty")
					.param("type", "hamster")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet name should have an error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Pet name should be rejected as a duplicate",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processUpdateFormWithInvalidBirthDate() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", " ")
					.param("birthDate", "2015/02/12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet birth date should have an error",
						model().attributeHasFieldErrors("pet", "birthDate")))
				.andExpect(withMessage("Malformed birth date should be rejected",
						model().attributeHasFieldErrorCode("pet", "birthDate", "typeMismatch")))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processUpdateFormWithBlankName() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", "  ")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet name should have an error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Pet name should be required",
						model().attributeHasFieldErrorCode("pet", "name", "required")))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processUpdateFormWithDataIntegrityViolation() throws Exception {
			given(owners.saveAndFlush(any(Owner.class)))
				.willThrow(new DataIntegrityViolationException("Duplicate key: unique_owner_pet_name"));
			mockMvc
				.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", "Betty")
					.param("type", "hamster")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("Owner should have no binding errors", model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("Pet should have binding errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Pet name should have an error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Pet name should be rejected as a duplicate",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Response should be OK", status().isOk()))
				.andExpect(withMessage("Pet form should be rendered", view().name("pets/createOrUpdatePetForm")));
		}

	}

}
