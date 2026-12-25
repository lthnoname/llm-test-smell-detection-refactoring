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

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private OwnerRepository owners;

	@MockitoBean
	private PetTypeRepository types;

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
			.andExpect(withMessage("Expected a successful form response", status().isOk()))
			.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")))
			.andExpect(withMessage("Expected the pet model attribute", model().attributeExists("pet")));
	}

	@Test
	void processCreationFormSuccess() throws Exception {
		mockMvc
			.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
				.param("type", "hamster")
				.param("birthDate", "2015-02-12"))
			.andExpect(withMessage("Expected a redirect after saving the pet", status().is3xxRedirection()))
			.andExpect(withMessage("Expected a redirect to the owner", view().name("redirect:/owners/{ownerId}")));
	}

	@Nested
	class ProcessCreationFormHasErrors {

		@Test
		void processCreationFormWithBlankName() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "\t \n")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet name error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Expected a required pet name error",
						model().attributeHasFieldErrorCode("pet", "name", "required")))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithDuplicateName() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "petty")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet name error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Expected a duplicate pet name error",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithMissingPetType() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet type error", model().attributeHasFieldErrors("pet", "type")))
				.andExpect(withMessage("Expected a required pet type error",
						model().attributeHasFieldErrorCode("pet", "type", "required")))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithInvalidBirthDate() throws Exception {
			LocalDate currentDate = LocalDate.now();
			String futureBirthDate = currentDate.plusMonths(1).toString();

			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
					.param("birthDate", futureBirthDate))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet birth date error",
						model().attributeHasFieldErrors("pet", "birthDate")))
				.andExpect(withMessage("Expected a birth date binding error",
						model().attributeHasFieldErrorCode("pet", "birthDate", "typeMismatch.birthDate")))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processCreationFormWithDataIntegrityViolation() throws Exception {
			given(owners.saveAndFlush(any(Owner.class)))
				.willThrow(new DataIntegrityViolationException("Duplicate key: unique_owner_pet_name"));
			mockMvc
				.perform(post("/owners/{ownerId}/pets/new", TEST_OWNER_ID).param("name", "Betty")
					.param("type", "hamster")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet name error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Expected a duplicate pet name error",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void initUpdateForm() throws Exception {
			mockMvc.perform(get("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet model attribute", model().attributeExists("pet")))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

	}

	@Test
	void processUpdateFormSuccess() throws Exception {
		mockMvc
			.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", "Betty")
				.param("type", "hamster")
				.param("birthDate", "2015-02-12"))
			.andExpect(withMessage("Expected a redirect after saving the pet", status().is3xxRedirection()))
			.andExpect(withMessage("Expected a redirect to the owner", view().name("redirect:/owners/{ownerId}")));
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
			.andExpect(withMessage("Expected a redirect after saving the pet", status().is3xxRedirection()))
			.andExpect(withMessage("Expected a redirect to the owner", view().name("redirect:/owners/{ownerId}")));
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
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet name error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Expected a duplicate pet name error",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processUpdateFormWithInvalidBirthDate() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", " ")
					.param("birthDate", "2015/02/12"))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet birth date error",
						model().attributeHasFieldErrors("pet", "birthDate")))
				.andExpect(withMessage("Expected a birth date type mismatch",
						model().attributeHasFieldErrorCode("pet", "birthDate", "typeMismatch")))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processUpdateFormWithBlankName() throws Exception {
			mockMvc
				.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", "  ")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet name error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Expected a required pet name error",
						model().attributeHasFieldErrorCode("pet", "name", "required")))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

		@Test
		void processUpdateFormWithDataIntegrityViolation() throws Exception {
			given(owners.saveAndFlush(any(Owner.class)))
				.willThrow(new DataIntegrityViolationException("Duplicate key: unique_owner_pet_name"));
			mockMvc
				.perform(post("/owners/{ownerId}/pets/{petId}/edit", TEST_OWNER_ID, TEST_PET_ID).param("name", "Betty")
					.param("type", "hamster")
					.param("birthDate", "2015-02-12"))
				.andExpect(withMessage("The owner should have no validation errors",
						model().attributeHasNoErrors("owner")))
				.andExpect(withMessage("The pet should have validation errors", model().attributeHasErrors("pet")))
				.andExpect(withMessage("Expected a pet name error", model().attributeHasFieldErrors("pet", "name")))
				.andExpect(withMessage("Expected a duplicate pet name error",
						model().attributeHasFieldErrorCode("pet", "name", "duplicate")))
				.andExpect(withMessage("Expected a successful form response", status().isOk()))
				.andExpect(withMessage("Expected the pet form view", view().name("pets/createOrUpdatePetForm")));
		}

	}

}
